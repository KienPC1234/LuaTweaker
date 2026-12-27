package com.luatweaker.dimension;

import com.luatweaker.api.dimension.IDimensionService;
import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.service.AppliedEventHelper;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.noise.NoiseServiceImpl;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * Stores parsed dimension configs, Lua terrain/biome callbacks and portal
 * mappings; teleports players through the platform abstraction layer.
 *
 * <p>Terrain has three modes per dimension, selected by the last terrain setter called:
 * {@link TerrainMode#LEGACY} (per-column Lua generator plus pickers),
 * {@link TerrainMode#CHUNK} (one batch callback per chunk) and
 * {@link TerrainMode#SPEC} (declarative spec evaluated natively).</p>
 *
 * <p>Thread-safety: chunk generation runs on worker threads; all maps are
 * concurrent and callbacks are invoked through the (synchronized) engine
 * entry points. {@link #getGenerationVersion()} is bumped whenever terrain
 * definitions change so long-lived chunk generators can drop stale caches.</p>
 */
public class DimensionServiceImpl implements IDimensionService {

    /** Minecraft resource-location charset: [a-z0-9_.-] for path, optional [a-z0-9_.-] namespace. */
    private static final Pattern RESOURCE_LOCATION = LuaTableValues.RESOURCE_LOCATION;

    private final ILuaEngine engine;
    private final DimensionColumnSampler columnSampler;
    private final Map<String, DimensionConfig> configs = new ConcurrentHashMap<>();
    private final Map<String, ILuaValue> terrainGenerators = new ConcurrentHashMap<>();
    private final Map<String, ILuaValue> biomeProviders = new ConcurrentHashMap<>();
    private final Map<String, ILuaValue> blockPickers = new ConcurrentHashMap<>();
    private final Map<String, ILuaValue> strataPickers = new ConcurrentHashMap<>();
    private final Map<String, ILuaValue> chunkTerrains = new ConcurrentHashMap<>();
    private final Map<String, ILuaValue> biomeBatches = new ConcurrentHashMap<>();
    private final Map<String, TerrainSpec> terrainSpecs = new ConcurrentHashMap<>();
    private final Map<String, TerrainSpec> caveSpecs = new ConcurrentHashMap<>();
    private final Map<String, TerrainMode> terrainModes = new ConcurrentHashMap<>();
    private final Map<String, SpawnPoint> spawnPoints = new ConcurrentHashMap<>();
    private final Map<String, String> portals = new ConcurrentHashMap<>();
    private final AtomicLong generationVersion = new AtomicLong(1);

    /** Columns in one chunk (16 x 16); a batch terrain callback returns exactly this many heights. */
    public static final int CHUNK_COLUMNS = 256;
    /** Cells in the 4 x 4 quart grid a batch biome callback returns. */
    public static final int BIOME_QUART_CELLS = 16;
    /**
     * Upper bound on sparse block overrides returned by one batch terrain callback.
     * A full 16 x 320 x 16 volume is 81 920 entries; the cap leaves room for taller
     * dimensions while still rejecting runaway tables before they exhaust the heap.
     */
    public static final int MAX_CHUNK_OVERRIDES = 262_144;

    /** Shared empty result for dimensions without a batch biome provider. */
    private static final String[] EMPTY_BIOME_BATCH = new String[0];

    static final String DIMENSION_PREFIX = "Dimension '";
    private static final String UNKNOWN_DIMENSION_PREFIX = "Unknown dimension '";
    private static final String PARAM_BLOCK_ID = "blockId";
    private static final String BLOCK_PICKER_PREFIX = "Block picker for '";
    static final String CHUNK_CALLBACK_PREFIX = "Chunk terrain callback for '";
    static final String CHUNK_AT = "' chunk (";

    /**
     * How a dimension's terrain is produced. The last terrain setter called wins,
     * so switching a dimension back to the per-column API is always possible.
     */
    public enum TerrainMode { LEGACY, CHUNK, SPEC }

    /** Custom spawn position for a dimension (overrides the config defaults). */
    public record SpawnPoint(int x, int z) {}

    /**
     * One chunk produced by the batch terrain callback: raw (absolute) surface Y
     * per column, the top block id per column and sparse column overrides.
     */
    public record ChunkTerrainResult(@NotNull int[] heights,
                                     @NotNull String[] surfaces,
                                     @NotNull Map<Integer, Map<Integer, String>> overrides) {}

    public DimensionServiceImpl(@NotNull ILuaEngine engine) {
        this.engine = engine;
        this.columnSampler = new DimensionColumnSampler(this, engine);
    }

    @Override
    public void create(@NotNull String dimensionId, @NotNull ILuaValue config) {
        validateDimensionId(dimensionId);
        if (config == null || !config.isTable()) {
            throw new IllegalArgumentException("config must be a table for dimension '" + dimensionId + "'");
        }
        DimensionConfig parsed = DimensionConfigParser.parse(dimensionId, config.asTable());
        configs.put(dimensionId, parsed);
        generationVersion.incrementAndGet();
        LuaTweakerLog.get().info(LogStage.SYSTEM,
                "Dimension registered: " + dimensionId + " (minY=" + parsed.minHeight()
                        + ", maxY=" + parsed.maxHeight() + ", surface=" + parsed.surfaceBlock()
                        + ", biomes=" + parsed.biomes().size() + ")");
    }

    @Override
    public void setTerrainGenerator(@NotNull String dimensionId, @NotNull Object luaFunction) {
        validateDimensionId(dimensionId);
        ILuaValue fn = asFunction(luaFunction, "terrain generator");
        terrainGenerators.put(dimensionId, fn);
        terrainModes.put(dimensionId, TerrainMode.LEGACY);
        generationVersion.incrementAndGet();
    }

    @Override
    public void setChunkTerrain(@NotNull String dimensionId, @NotNull Object luaFunction) {
        validateDimensionId(dimensionId);
        ILuaValue fn = asFunction(luaFunction, "chunk terrain generator");
        chunkTerrains.put(dimensionId, fn);
        terrainModes.put(dimensionId, TerrainMode.CHUNK);
        generationVersion.incrementAndGet();
        if (terrainGenerators.containsKey(dimensionId) || blockPickers.containsKey(dimensionId)
                || strataPickers.containsKey(dimensionId)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    DIMENSION_PREFIX + dimensionId + "' now uses a chunk terrain callback; "
                            + "SetTerrainGenerator/SetBlockPicker/SetStrataPicker are no longer called");
        }
    }

    @Override
    public void setBiomeBatch(@NotNull String dimensionId, @NotNull Object luaFunction) {
        validateDimensionId(dimensionId);
        ILuaValue fn = asFunction(luaFunction, "biome batch provider");
        if (biomeProviders.containsKey(dimensionId)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    DIMENSION_PREFIX + dimensionId + "' now uses a batch biome provider; "
                            + "SetBiomeProvider is no longer called");
        }
        biomeBatches.put(dimensionId, fn);
        biomeProviders.remove(dimensionId);
        generationVersion.incrementAndGet();
    }

    @Override
    public void setTerrainSpec(@NotNull String dimensionId, @NotNull ILuaValue spec) {
        validateDimensionId(dimensionId);
        DimensionConfig config = configs.get(dimensionId);
        if (config == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId
                    + "'; call Dimensions:Create(\"" + dimensionId + "\", {...}) first");
        }
        TerrainSpec parsed = TerrainSpecParser.parse(dimensionId, spec, config);
        if (terrainGenerators.containsKey(dimensionId) || chunkTerrains.containsKey(dimensionId)
                || blockPickers.containsKey(dimensionId) || strataPickers.containsKey(dimensionId)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    DIMENSION_PREFIX + dimensionId + "' now uses a declarative terrain spec; "
                            + "the Lua terrain generator and per-column pickers are no longer called");
        }
        terrainSpecs.put(dimensionId, parsed);
        terrainModes.put(dimensionId, TerrainMode.SPEC);
        generationVersion.incrementAndGet();
        LuaTweakerLog.get().info(LogStage.SYSTEM,
                "Terrain spec registered for '" + dimensionId + "': " + parsed.heightLayers().size()
                        + " height layer(s), " + parsed.spline().size() + " spline point(s), "
                        + parsed.surfaceRules().size() + " surface rule(s)"
                        + (parsed.density() != null
                            ? ", 3D density (" + parsed.density().layers().size() + " layer(s))"
                            : ""));
    }

    @Override
    public void setBiomeProvider(@NotNull String dimensionId, @NotNull Object luaFunction) {
        validateDimensionId(dimensionId);
        ILuaValue fn = asFunction(luaFunction, "biome provider");
        biomeProviders.put(dimensionId, fn);
        biomeBatches.remove(dimensionId);
        generationVersion.incrementAndGet();
    }

    @Override
    public void setCaveSpec(@NotNull String dimensionId, @NotNull ILuaValue spec) {
        validateDimensionId(dimensionId);
        DimensionConfig config = configs.get(dimensionId);
        if (config == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId
                    + "'; call Dimensions:Create(\"" + dimensionId + "\", {...}) first");
        }
        TerrainSpec parsed = TerrainSpecParser.parse(dimensionId, spec, config);
        if (parsed.density() == null) {
            throw new IllegalArgumentException("cave spec for '" + dimensionId
                    + "' needs a 'density' section with 3D layers");
        }
        caveSpecs.put(dimensionId, parsed);
        generationVersion.incrementAndGet();
        LuaTweakerLog.get().info(LogStage.SYSTEM,
                "Cave spec registered for '" + dimensionId + "': "
                        + parsed.density().layers().size() + " 3D layer(s), threshold "
                        + parsed.density().threshold() + ", cells "
                        + parsed.density().cellSize() + "x" + parsed.density().cellHeight());
    }

    @Override
    public void registerPortal(@NotNull String blockId, @NotNull String targetDimension) {
        BiomeJson.validateId(PARAM_BLOCK_ID, blockId);
        validateDimensionId(targetDimension);
        portals.put(blockId, targetDimension);
        LuaTweakerLog.get().info(LogStage.SYSTEM,
                "Portal registered: " + blockId + " -> " + targetDimension);
    }

    /** Returns the dimension a portal block leads to, or null. */
    @Nullable
    @Override
    public String getPortalTarget(@NotNull String blockId) {
        BiomeJson.validateId(PARAM_BLOCK_ID, blockId);
        return portals.get(blockId);
    }

    /**
     * Runtime portal consumer: when a player uses a block, the platform
     * block-use path calls this with the used block id. A registered portal
     * source teleports through {@link #teleportTo} (the same code path as the
     * Lua {@code Dimensions:TeleportTo} call); an unregistered id is a no-op
     * returning false.
     *
     * <p>No nether-style frame validation is performed: no frame-check helper
     * exists in the codebase, so any use of the portal block teleports. Mod
     * authors wanting frame gates can check block state in Lua instead.
     */
    public boolean tryUsePortal(@NotNull IEntity player, @NotNull String blockId) {
        if (player == null) {
            throw new IllegalArgumentException("tryUsePortal requires a valid player entity");
        }
        BiomeJson.validateId(PARAM_BLOCK_ID, blockId);
        String target = portals.get(blockId);
        if (target == null) {
            return false;
        }
        teleportTo(player, target);
        AppliedEventHelper.fire("PortalUsed", Map.of(
            PARAM_BLOCK_ID, blockId,
            "targetDimension", target,
            "playerName", player.getName()));
        return true;
    }

    /**
     * Sets a block picker callback: {@code function(x, z, surfaceY, minY) -> {[y] = blockId, ...}}.
     * Returned overrides replace the default column fill at those Y positions
     * (use "minecraft:air" to carve caves).
     */
    @Override
    public void setBlockPicker(@NotNull String dimensionId, @NotNull Object luaFunction) {
        validateDimensionId(dimensionId);
        ILuaValue fn = asFunction(luaFunction, "block picker");
        if (getTerrainMode(dimensionId) != TerrainMode.LEGACY) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    BLOCK_PICKER_PREFIX + dimensionId + "' is ignored: the dimension terrain is produced by "
                            + "a chunk terrain callback or a terrain spec");
        }
        blockPickers.put(dimensionId, fn);
        generationVersion.incrementAndGet();
    }

    @Override
    public void setStrataPicker(@NotNull String dimensionId, @NotNull Object luaFunction) {
        validateDimensionId(dimensionId);
        ILuaValue fn = asFunction(luaFunction, "strata picker");
        if (getTerrainMode(dimensionId) != TerrainMode.LEGACY) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Strata picker for '" + dimensionId + "' is ignored: the dimension terrain is produced by "
                            + "a chunk terrain callback or a terrain spec");
        }
        strataPickers.put(dimensionId, fn);
        generationVersion.incrementAndGet();
    }

    /**
     * Invokes the strata picker for one column and returns validated depth
     * overrides (depth from the surface -> block id). Empty when no picker is set.
     */
    @NotNull
    public Map<Integer, String> computeStrataOverrides(@NotNull String dimensionId, int x, int z, int surfaceY) {
        ILuaValue picker = strataPickers.get(dimensionId);
        if (picker == null) {
            return Map.of();
        }
        ILuaValue result = engine.callFunction(picker,
                engine.wrapNumber(x), engine.wrapNumber(z), engine.wrapNumber(surfaceY));
        if (result == null || result.isNil() || !result.isTable()) {
            return Map.of();
        }
        return collectStrataOverrides(result.asTable(), dimensionId);
    }

    @NotNull
    private static Map<Integer, String> collectStrataOverrides(@NotNull ILuaTable table,
            @NotNull String dimensionId) {
        Map<Integer, String> overrides = new ConcurrentHashMap<>();
        for (Map.Entry<ILuaValue, ILuaValue> entry : table.asMap().entrySet()) {
            Integer depth = strataDepth(entry.getKey(), dimensionId);
            String blockId = depth == null ? null : strataBlock(entry.getValue(), dimensionId, depth);
            if (depth != null && blockId != null) {
                overrides.put(depth, blockId);
            }
        }
        return overrides;
    }

    @Nullable
    private static Integer strataDepth(@Nullable ILuaValue depthVal, @NotNull String dimensionId) {
        if (depthVal == null || !depthVal.isNumber()) {
            return null;
        }
        int depth = depthVal.asInt();
        if (depth <= 0 || depth > 512) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Strata picker for '" + dimensionId + "' returned out-of-range depth " + depth + "; ignoring");
            return null;
        }
        return depth;
    }

    @Nullable
    private static String strataBlock(@Nullable ILuaValue blockVal, @NotNull String dimensionId, int depth) {
        if (blockVal == null || blockVal.isNil() || !blockVal.isString()) {
            return null;
        }
        String blockId = blockVal.asString();
        if (!RESOURCE_LOCATION.matcher(blockId).matches()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Strata picker for '" + dimensionId + "' returned invalid block id '" + blockId + "' at depth " + depth);
            return null;
        }
        return blockId;
    }

    /** Returns the strata picker callback for the dimension, or null. */
    @Nullable
    public ILuaValue getStrataPicker(@NotNull String dimensionId) {
        return strataPickers.get(dimensionId);
    }

    /** Returns the block picker callback for the dimension, or null. */
    @Nullable
    public ILuaValue getBlockPicker(@NotNull String dimensionId) {
        return blockPickers.get(dimensionId);
    }

    /**
     * Invokes the block picker for one column and returns validated overrides
     * (Y -> blockId) inside [minY, maxY-1]. Empty when no picker is set.
     */
    @NotNull
    public Map<Integer, String> computeBlockOverrides(@NotNull String dimensionId, int x, int z,
                                                      int surfaceY, int minY, int maxY) {
        ILuaValue picker = blockPickers.get(dimensionId);
        if (picker == null) {
            return Map.of();
        }
        ILuaValue result = engine.callFunction(picker,
                engine.wrapNumber(x), engine.wrapNumber(z),
                engine.wrapNumber(surfaceY), engine.wrapNumber(minY));
        if (result == null || result.isNil()) {
            return Map.of();
        }
        if (!result.isTable()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    BLOCK_PICKER_PREFIX + dimensionId + "' returned a non-table; ignoring overrides");
            return Map.of();
        }
        Map<Integer, String> overrides = new ConcurrentHashMap<>();
        ILuaTable table = result.asTable();
        for (Map.Entry<ILuaValue, ILuaValue> entry : table.asMap().entrySet()) {
            putBlockOverride(overrides, entry, dimensionId, minY, maxY);
        }
        return overrides;
    }

    private void putBlockOverride(@NotNull Map<Integer, String> overrides,
            @NotNull Map.Entry<ILuaValue, ILuaValue> entry,
            @NotNull String dimensionId, int minY, int maxY) {
        Integer y = blockOverrideY(entry.getKey());
        String blockId = y == null ? null : blockOverrideId(entry.getValue(), dimensionId, y);
        if (y == null || blockId == null) {
            return;
        }
        if (y < minY || y >= maxY) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    BLOCK_PICKER_PREFIX + dimensionId + "' returned out-of-range Y " + y
                            + " (range " + minY + ".." + (maxY - 1) + "); ignoring");
            return;
        }
        overrides.put(y, blockId);
    }

    @Nullable
    private static Integer blockOverrideY(@Nullable ILuaValue yVal) {
        if (yVal == null || !yVal.isNumber()) {
            return null;
        }
        return yVal.asInt();
    }

    @Nullable
    private String blockOverrideId(@Nullable ILuaValue blockVal, @NotNull String dimensionId, int y) {
        if (blockVal == null || blockVal.isNil() || !blockVal.isString()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    BLOCK_PICKER_PREFIX + dimensionId + "' returned invalid entry at Y " + y);
            return null;
        }
        String blockId = blockVal.asString();
        if (!RESOURCE_LOCATION.matcher(blockId).matches()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    BLOCK_PICKER_PREFIX + dimensionId + "' returned invalid block id '" + blockId + "' at Y " + y);
            return null;
        }
        return blockId;
    }

    /** Sets a custom spawn position for the dimension. */
    @Override
    public void setSpawnPoint(@NotNull String dimensionId, int x, int z) {
        validateDimensionId(dimensionId);
        spawnPoints.put(dimensionId, new SpawnPoint(x, z));
        LuaTweakerLog.get().info(LogStage.SYSTEM,
                "Spawn point set for '" + dimensionId + "': (" + x + ", " + z + ")");
    }

    /** Returns the spawn point (runtime override, else config), or null. */
    @Nullable
    public SpawnPoint getSpawnPoint(@NotNull String dimensionId) {
        SpawnPoint override = spawnPoints.get(dimensionId);
        if (override != null) {
            return override;
        }
        DimensionConfig config = configs.get(dimensionId);
        if (config != null && config.spawnX() != null && config.spawnZ() != null) {
            return new SpawnPoint(config.spawnX(), config.spawnZ());
        }
        return null;
    }

    @Override
    public void teleportTo(@NotNull IEntity player, @NotNull String dimensionId) {
        validateDimensionId(dimensionId);
        requireRegisteredDimension(dimensionId);
        Object raw = player != null ? player.getRawEntity() : null;
        if (raw == null) {
            throw new IllegalArgumentException("teleportTo requires a valid player entity");
        }
        requirePlatformReady("teleport");
        boolean ok = Platform.getDimension().teleportToDimension(raw, dimensionId);
        if (!ok) {
            throw new IllegalStateException("Dimension level '" + dimensionId
                    + "' is not loaded; the server must create the world first");
        }
    }

    private void requireRegisteredDimension(@NotNull String dimensionId) {
        if (configs.get(dimensionId) == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId
                    + "'. Call Dimensions:Create(\"" + dimensionId + "\", {...}) first.");
        }
    }

    private static void requirePlatformReady(@NotNull String action) {
        if (!Platform.isInitialized()) {
            throw new IllegalStateException("Platform is not initialized; cannot " + action + " (unit-test environment?)");
        }
    }

    @Override
    @Nullable
    public Object getDimension(@NotNull String dimensionId) {
        validateDimensionId(dimensionId);
        DimensionConfig cfg = configs.get(dimensionId);
        if (cfg == null) {
            return null;
        }
        return buildInfoTable(cfg);
    }

    // -------------------------------------------------------------------------
    // Queries for the platform provider / chunk generator
    // -------------------------------------------------------------------------

    /** Returns the parsed config, or null when the dimension is unknown. */
    @Nullable
    public DimensionConfig getConfig(@NotNull String dimensionId) {
        return configs.get(dimensionId);
    }

    /** Returns all registered dimension ids, sorted for deterministic order. */
    @Override
    public @NotNull List<String> getDimensionIds() {
        List<String> ids = new ArrayList<>(configs.keySet());
        ids.sort(String::compareTo);
        return List.copyOf(ids);
    }

    @Override
    public @Nullable String getEntityDimension(@NotNull IEntity entity) {
        if (entity == null) {
            throw new IllegalArgumentException("getEntityDimension requires a valid entity");
        }
        Object raw = entity.getRawEntity();
        if (raw == null) {
            throw new IllegalArgumentException("getEntityDimension requires a valid entity");
        }
        requirePlatformReady("query entity dimension");
        return Platform.getDimension().getEntityDimensionId(raw);
    }

    /** Returns the terrain generator Lua function for the dimension, or null. */
    @Nullable
    public ILuaValue getTerrainGenerator(@NotNull String dimensionId) {
        return terrainGenerators.get(dimensionId);
    }

    /** Returns the biome provider Lua function for the dimension, or null. */
    @Nullable
    public ILuaValue getBiomeProvider(@NotNull String dimensionId) {
        return biomeProviders.get(dimensionId);
    }

    /** blockId -> targetDimension for every registered portal. */
    public Map<String, String> getPortals() {
        return Map.copyOf(portals);
    }

    /** Bumped whenever any terrain definition changes (create/setTerrainGenerator/setBiomeProvider). */
    public long getGenerationVersion() {
        return generationVersion.get();
    }

    /**
     * Invokes the terrain generator callback: {@code function(x, z, baseHeight) -> height, blockId}.
     * Falls back to the config surface block when the callback is absent.
     * Returns the resolved surface height and the top block id.
     */
    public TerrainResult computeTerrain(@NotNull String dimensionId, int x, int z, int baseHeight) {
        DimensionConfig cfg = requireTerrainConfig(dimensionId);
        ILuaValue generator = terrainGenerators.get(dimensionId);
        if (generator == null) {
            return new TerrainResult(baseHeight, cfg.surfaceBlock());
        }
        TerrainResult generated = resolveGeneratedTerrain(generator, dimensionId, x, z, baseHeight, cfg);
        if (generated != null) {
            return generated;
        }
        LuaTweakerLog.get().warn(LogStage.SYSTEM,
                "Terrain generator for '" + dimensionId + "' returned no valid height at (" + x + ", " + z
                        + "); falling back to baseHeight " + baseHeight);
        return new TerrainResult(baseHeight, cfg.surfaceBlock());
    }

    private DimensionConfig requireTerrainConfig(@NotNull String dimensionId) {
        DimensionConfig cfg = configs.get(dimensionId);
        if (cfg == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId + "' during terrain generation");
        }
        return cfg;
    }

    @Nullable
    private TerrainResult resolveGeneratedTerrain(@NotNull ILuaValue generator, @NotNull String dimensionId,
            int x, int z, int baseHeight, @NotNull DimensionConfig cfg) {
        ILuaValue[] results = engine.callFunctionMulti(generator,
                engine.wrapNumber(x), engine.wrapNumber(z), engine.wrapNumber(baseHeight));
        if (results.length < 1 || !results[0].isNumber()) {
            return null;
        }
        double height = results[0].asDouble();
        if (!Double.isFinite(height)) {
            return null;
        }
        String blockId = results.length >= 2 && results[1].isString()
                ? results[1].asString() : cfg.surfaceBlock();
        if (!RESOURCE_LOCATION.matcher(blockId).matches()) {
            throw new IllegalStateException("Terrain generator for '" + dimensionId
                    + "' returned invalid block id '" + blockId + "'");
        }
        return new TerrainResult((int) Math.floor(height), blockId);
    }

    /** Result of one column computation: surface Y + top block id. */
    public record TerrainResult(int height, @NotNull String blockId) {}

    /**
     * Result of the full per-column surface computation: the final surface
     * height and the top block id. Ground columns fill down to minHeight;
     * the Lua block picker may override any Y (e.g. carve void or place
     * floating structures).
     */
    public record SurfaceResult(int height, @NotNull String blockId) {
        public static SurfaceResult ground(int height, String blockId) {
            return new SurfaceResult(height, blockId);
        }
    }

    /**
     * Computes the final surface for one column: terrain generator callback,
     * fallback to the config surface block when absent. Pure logic - the
     * chunk generator only turns the result into blocks.
     */
    @NotNull
    public SurfaceResult computeSurface(@NotNull String dimensionId, int x, int z, int baseHeight) {
        requireTerrainConfig(dimensionId);
        TerrainResult terrain = computeTerrain(dimensionId, x, z, baseHeight);
        return SurfaceResult.ground(terrain.height(), terrain.blockId());
    }

    /**
     * Single source of truth for biome decisions: the Lua biome provider when
     * set, otherwise the deterministic weighted pick over the configured
     * biomes (grouped into `biomeSize` cells). Returns null when the dimension
     * has no biomes.
     */
    @Nullable
    public String computeBiomeId(@NotNull String dimensionId, int x, int z) {
        String providerResult = computeBiome(dimensionId, x, z);
        if (providerResult != null) {
            return providerResult;
        }
        DimensionConfig cfg = configs.get(dimensionId);
        if (cfg == null || cfg.biomes().isEmpty()) {
            return null;
        }
        List<DimensionConfig.BiomeEntry> biomes = cfg.biomes();
        int[] weights = new int[biomes.size()];
        for (int i = 0; i < biomes.size(); i++) {
            weights[i] = biomes.get(i).weight();
        }
        return biomes.get(BiomeWeightPicker.pickIndex(x, z, cfg.biomeSize(), weights)).id();
    }

    /**
     * Invokes the biome provider callback: {@code function(x, z) -> biomeId}.
     * Returns null when no provider is set or the callback produced no string.
     */
    @Nullable
    public String computeBiome(@NotNull String dimensionId, int x, int z) {
        ILuaValue provider = biomeProviders.get(dimensionId);
        if (provider == null) {
            return null;
        }
        ILuaValue result = engine.callFunction(provider, engine.wrapNumber(x), engine.wrapNumber(z));
        if (result != null && result.isString()) {
            return result.asString();
        }
        LuaTweakerLog.get().warn(LogStage.SYSTEM,
                "Biome provider for '" + dimensionId + "' returned no biome id at (" + x + ", " + z + ")");
        return null;
    }

    // -------------------------------------------------------------------------
    // Batch terrain / biome (one Lua call per chunk)
    // -------------------------------------------------------------------------

    /** Effective terrain mode; {@link TerrainMode#LEGACY} when nothing else was registered. */
    @NotNull
    public TerrainMode getTerrainMode(@NotNull String dimensionId) {
        return terrainModes.getOrDefault(dimensionId, TerrainMode.LEGACY);
    }

    /** True when a batch chunk terrain callback is registered (regardless of the active mode). */
    public boolean hasChunkTerrain(@NotNull String dimensionId) {
        return chunkTerrains.containsKey(dimensionId);
    }

    /** True when a batch biome provider is registered. */
    public boolean hasBiomeBatch(@NotNull String dimensionId) {
        return biomeBatches.containsKey(dimensionId);
    }

    /** True when a declarative terrain spec is registered (regardless of the active mode). */
    public boolean hasTerrainSpec(@NotNull String dimensionId) {
        return terrainSpecs.containsKey(dimensionId);
    }

    /** Returns the registered declarative terrain spec, or null. */
    @Nullable
    public TerrainSpec getTerrainSpec(@NotNull String dimensionId) {
        return terrainSpecs.get(dimensionId);
    }

    /** True when a cave spec is registered for the dimension. */
    public boolean hasCaveSpec(@NotNull String dimensionId) {
        return caveSpecs.containsKey(dimensionId);
    }

    /** Returns the registered cave spec, or null. */
    @Nullable
    public TerrainSpec getCaveSpec(@NotNull String dimensionId) {
        return caveSpecs.get(dimensionId);
    }

    // -------------------------------------------------------------------------
    // World queries (same pipeline as generation, no Minecraft access)
    // -------------------------------------------------------------------------

    /** Upper bound for {@link #findSurface}: 64 blocks is a 9 x 9 chunk scan. */
    public static final int MAX_SURFACE_SEARCH = 64;

    /**
     * Surface Y of one world column, or {@code minY - 1} for a void column.
     *
     * <p>SPEC dimensions sample one column (or one chunk density field); CHUNK dimensions run
     * the chunk callback once per call, so bulk reads should use {@link #previewChunk}.</p>
     */
    @Override
    public int getColumnHeight(@NotNull String dimensionId, int x, int z) {
        return columnSampler.getColumnHeight(requireConfig(dimensionId), x, z);
    }

    /** Top block id of a world column, or null when the column has no ground. */
    @Nullable
    @Override
    public String getSurfaceBlock(@NotNull String dimensionId, int x, int z) {
        return columnSampler.getSurfaceBlock(requireConfig(dimensionId), x, z);
    }

    /**
     * Local slope in blocks per block: the larger of the central X and Z height differences.
     * Void columns report 0.
     */
    @Override
    public double getSlope(@NotNull String dimensionId, int x, int z) {
        return columnSampler.getSlope(requireConfig(dimensionId), x, z);
    }

    /** Biome id the biome source resolves at a world position (never null when biomes exist). */
    @NotNull
    @Override
    public String getBiomeAt(@NotNull String dimensionId, int x, int z) {
        return columnSampler.getBiomeAt(requireConfig(dimensionId), x, z);
    }

    /**
     * Samples one chunk without touching Minecraft: heights, top blocks, slopes and the
     * 4 x 4 biome quart grid. Terrain and biome pipelines run once each.
     */
    @NotNull
    @Override
    public ILuaTable previewChunk(@NotNull String dimensionId, int chunkX, int chunkZ) {
        return columnSampler.previewChunk(requireConfig(dimensionId), chunkX, chunkZ);
    }

    /**
     * Nearest buildable surface within {@code radius} blocks: not void, and not underwater
     * when the dimension fills water. Chunks are scanned once each, by ring, so the nearest
     * ring wins.
     */
    @Nullable
    @Override
    public ILuaTable findSurface(@NotNull String dimensionId, int x, int z, int radius) {
        return columnSampler.findSurface(requireConfig(dimensionId), x, z, radius);
    }

    private DimensionConfig requireConfig(@NotNull String dimensionId) {
        DimensionConfig cfg = configs.get(dimensionId);
        if (cfg == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId + "'");
        }
        return cfg;
    }

    /**
     * Builds a native sampler for the dimension's terrain spec.
     *
     * <p>The sampler snapshots the current noise seed, so a later {@code Noise:SetSeed} takes
     * effect on the next chunk (a new sampler is built for every chunk cache miss).</p>
     *
     * @return null when the dimension has no terrain spec
     * @throws IllegalStateException when the noise module is not registered
     */
    @Nullable
    public TerrainSampler createTerrainSampler(@NotNull String dimensionId) {
        TerrainSpec spec = terrainSpecs.get(dimensionId);
        if (spec == null) {
            return null;
        }
        return createSampler(dimensionId, spec, "terrain spec");
    }

    /**
     * Builds a native sampler for the dimension's cave spec.
     *
     * @return null when the dimension has no cave spec
     * @throws IllegalStateException when the config or the noise module is missing
     */
    @Nullable
    public TerrainSampler createCaveSampler(@NotNull String dimensionId) {
        TerrainSpec spec = caveSpecs.get(dimensionId);
        if (spec == null) {
            return null;
        }
        return createSampler(dimensionId, spec, "cave spec");
    }

    @NotNull
    private TerrainSampler createSampler(@NotNull String dimensionId, @NotNull TerrainSpec spec,
                                         @NotNull String what) {
        DimensionConfig config = configs.get(dimensionId);
        if (config == null) {
            throw new IllegalStateException(DIMENSION_PREFIX + dimensionId + "' has a " + what + " but no config");
        }
        Object noiseService = LuaServiceRegistry.get("NoiseServiceImpl");
        if (!(noiseService instanceof NoiseServiceImpl noise)) {
            throw new IllegalStateException("The " + what + " for '" + dimensionId
                    + "' needs the Noise module; NoiseServiceImpl is not registered");
        }
        return new TerrainSampler(spec, noise.createSampler(), config);
    }

    /**
     * Runs the batch terrain callback once for a chunk.
     *
     * <p>Contract: {@code function(chunkX, chunkZ, ctx) -> heights, surfaces, overrides}.
     * Missing or non-numeric heights become void columns (documented, logged once per
     * chunk); a missing heights table aborts chunk generation loudly instead of silently
     * producing a flat world.</p>
     */
    @NotNull
    public ChunkTerrainResult computeChunkTerrain(@NotNull String dimensionId, int chunkX, int chunkZ) {
        DimensionConfig cfg = configs.get(dimensionId);
        if (cfg == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId + "' during terrain generation");
        }
        ILuaValue generator = chunkTerrains.get(dimensionId);
        if (generator == null) {
            throw new IllegalStateException(DIMENSION_PREFIX + dimensionId + "' has no chunk terrain callback");
        }
        ILuaValue[] results = engine.callFunctionMulti(generator,
                engine.wrapNumber(chunkX), engine.wrapNumber(chunkZ),
                createChunkContext(cfg, chunkX, chunkZ));

        int minY = cfg.minHeight();
        int maxY = cfg.maxHeight();
        int[] heights = ChunkCallbackParser.parseHeights(dimensionId, chunkX, chunkZ, results, minY);
        String[] surfaces = ChunkCallbackParser.parseSurfaces(dimensionId, chunkX, chunkZ, results, cfg.surfaceBlock());
        Map<Integer, Map<Integer, String>> overrides =
                ChunkOverridesParser.parseOverrides(dimensionId, chunkX, chunkZ, results, minY, maxY, MAX_CHUNK_OVERRIDES);
        return new ChunkTerrainResult(heights, surfaces, overrides);
    }

    /** Package-private for tests: the override cap is injected instead of reading the constant. */
    Map<Integer, Map<Integer, String>> parseChunkOverrides(String dimensionId, int chunkX, int chunkZ,
                                                           ILuaValue[] results, int minY, int maxY,
                                                           int maxOverrides) {
        return ChunkOverridesParser.parseOverrides(dimensionId, chunkX, chunkZ, results,
                minY, maxY, maxOverrides);
    }

    /**
     * Runs the batch biome provider once for a chunk.
     *
     * <p>Contract: {@code function(chunkX, chunkZ, ctx) -> table} with up to 16 biome ids
     * for the 4 x 4 quart grid ({@code index = qz * 4 + qx + 1}); nil entries fall back to
     * the weighted pick. Returns an empty array when no batch provider is registered.</p>
     */
    @NotNull
    public String[] computeBiomeBatch(@NotNull String dimensionId, int chunkX, int chunkZ) {
        ILuaValue provider = biomeBatches.get(dimensionId);
        if (provider == null) {
            return EMPTY_BIOME_BATCH;
        }
        DimensionConfig cfg = configs.get(dimensionId);
        if (cfg == null) {
            throw new IllegalArgumentException(UNKNOWN_DIMENSION_PREFIX + dimensionId + "' during biome lookup");
        }
        ILuaValue result = engine.callFunction(provider,
                engine.wrapNumber(chunkX), engine.wrapNumber(chunkZ),
                createChunkContext(cfg, chunkX, chunkZ));
        if (result == null || result.isNil()) {
            return EMPTY_BIOME_BATCH;
        }
        if (!result.isTable()) {
            throw new IllegalStateException("Batch biome provider for '" + dimensionId
                    + "' must return a table of up to " + BIOME_QUART_CELLS + " biome ids (chunk "
                    + chunkX + ", " + chunkZ + ")");
        }
        String[] ids = new String[BIOME_QUART_CELLS];
        ILuaTable table = result.asTable();
        int invalid = fillBatchIds(table, ids);
        if (invalid > 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Batch biome provider for '" + dimensionId + CHUNK_AT + chunkX + ", " + chunkZ
                            + ") returned " + invalid + " invalid biome id(s); falling back to the weighted pick");
        }
        return ids;
    }

    private int fillBatchIds(@NotNull ILuaTable table, @NotNull String... ids) {
        int invalid = 0;
        for (int i = 1; i <= BIOME_QUART_CELLS; i++) {
            ILuaValue value = table.rawget(i);
            String id = parseBiomeBatchEntry(value);
            if (id == null) {
                if (value != null && !value.isNil()) {
                    invalid++;
                }
                continue;
            }
            ids[i - 1] = id;
        }
        return invalid;
    }

    @Nullable
    private String parseBiomeBatchEntry(@Nullable ILuaValue value) {
        if (value == null || value.isNil()) {
            return null;
        }
        if (!value.isString() || !RESOURCE_LOCATION.matcher(value.asString()).matches()) {
            return null;
        }
        return value.asString();
    }

    private ILuaTable createChunkContext(DimensionConfig cfg, int chunkX, int chunkZ) {
        ILuaTable ctx = engine.createTable();
        ctx.rawset("chunkX", (double) chunkX);
        ctx.rawset("chunkZ", (double) chunkZ);
        ctx.rawset("minX", (double) (chunkX * 16));
        ctx.rawset("minZ", (double) (chunkZ * 16));
        ctx.rawset("minY", (double) cfg.minHeight());
        ctx.rawset("maxY", (double) cfg.maxHeight());
        ctx.rawset("seaLevel", (double) cfg.seaLevel());
        ctx.rawset("biomeSize", (double) cfg.biomeSize());
        return ctx;
    }

    private ILuaTable buildInfoTable(DimensionConfig cfg) {
        DimensionInfoTableBuilder.CapabilitySnapshot capabilities =
                new DimensionInfoTableBuilder.CapabilitySnapshot(
                        terrainGenerators.containsKey(cfg.id()),
                        biomeProviders.containsKey(cfg.id()),
                        blockPickers.containsKey(cfg.id()),
                        getTerrainMode(cfg.id()),
                        chunkTerrains.containsKey(cfg.id()),
                        biomeBatches.containsKey(cfg.id()),
                        terrainSpecs.containsKey(cfg.id()),
                        caveSpecs.containsKey(cfg.id()));
        return DimensionInfoTableBuilder.build(engine, cfg, spawnPoints.get(cfg.id()), capabilities, portals);
    }

    // -------------------------------------------------------------------------
    // Parsing helpers
    // -------------------------------------------------------------------------

    private static ILuaValue asFunction(Object luaFunction, String what) {
        if (!(luaFunction instanceof ILuaValue value) || !value.isFunction()) {
            throw new IllegalArgumentException(what + " must be a Lua function, got: "
                    + (luaFunction != null ? luaFunction.getClass().getSimpleName() : "nil"));
        }
        return value;
    }

    private static void validateDimensionId(String id) {
        if (id == null || id.indexOf(':') <= 0 || !RESOURCE_LOCATION.matcher(id).matches()) {
            throw new IllegalArgumentException("dimensionId must be a namespaced resource location "
                    + "(e.g. 'mymod:skylands'), got: " + id);
        }
    }
}

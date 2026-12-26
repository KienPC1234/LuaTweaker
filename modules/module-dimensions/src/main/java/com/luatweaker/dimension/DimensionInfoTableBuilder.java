package com.luatweaker.dimension;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;

/**
 * Serializes a {@link DimensionConfig} and its runtime capability snapshot into
 * the Lua table returned by {@code Dimensions:GetDimension}.
 */
final class DimensionInfoTableBuilder {

    private static final String WEIGHT_KEY = "weight";

    private DimensionInfoTableBuilder() {
    }

    /** Runtime flags attached alongside static {@link DimensionConfig} fields. */
    record CapabilitySnapshot(
            boolean hasTerrainGenerator,
            boolean hasBiomeProvider,
            boolean hasBlockPicker,
            @NotNull DimensionServiceImpl.TerrainMode terrainMode,
            boolean hasChunkTerrain,
            boolean hasBiomeBatch,
            boolean hasTerrainSpec,
            boolean hasCaveSpec) {
    }

    static @NotNull ILuaTable build(@NotNull ILuaEngine engine,
                                    @NotNull DimensionConfig cfg,
                                    @Nullable DimensionServiceImpl.SpawnPoint spawnOverride,
                                    @NotNull CapabilitySnapshot capabilities,
                                    @NotNull Map<String, String> portals) {
        ILuaTable table = engine.createTable();
        putDimensionFlags(table, cfg);
        putWorldShape(table, cfg);
        putSpawnPoint(table, cfg, spawnOverride);
        putCapabilities(table, capabilities);
        putEcologyTables(engine, table, cfg, portals);
        return table;
    }

    private static void putDimensionFlags(@NotNull ILuaTable table, @NotNull DimensionConfig cfg) {
        table.rawset("id", cfg.id());
        table.rawset("hasSkyLight", cfg.hasSkyLight());
        table.rawset("hasCeiling", cfg.hasCeiling());
        table.rawset("ultraWarm", cfg.ultraWarm());
        table.rawset("natural", cfg.natural());
        table.rawset("coordinateScale", cfg.coordinateScale());
        table.rawset("bedWorks", cfg.bedWorks());
        table.rawset("respawnAnchorWorks", cfg.respawnAnchorWorks());
        table.rawset("piglinSafe", cfg.piglinSafe());
        table.rawset("hasRaids", cfg.hasRaids());
        table.rawset("monsterSpawnLightLevel", cfg.monsterSpawnLightLevel());
        table.rawset("monsterSpawnBlockLightLimit", cfg.monsterSpawnBlockLightLimit());
        table.rawset("infiniburn", cfg.infiniburn());
        table.rawset("effectsLocation", cfg.effectsLocation());
        if (cfg.fixedTime() != null) {
            table.rawset("fixedTime", cfg.fixedTime());
        }
        table.rawset("skyColor", cfg.skyColor());
        table.rawset("fogColor", cfg.fogColor());
        table.rawset("ambientLight", cfg.ambientLight());
    }

    private static void putWorldShape(@NotNull ILuaTable table, @NotNull DimensionConfig cfg) {
        table.rawset("seaLevel", cfg.seaLevel());
        table.rawset("minHeight", cfg.minHeight());
        table.rawset("maxHeight", cfg.maxHeight());
        table.rawset("logicalHeight", cfg.logicalHeight());
        table.rawset("surfaceBlock", cfg.surfaceBlock());
        table.rawset("subsurfaceBlock", cfg.subsurfaceBlock());
        table.rawset("fillerBlock", cfg.fillerBlock());
        table.rawset("waterBlock", cfg.waterBlock());
        table.rawset("hasBedrock", cfg.hasBedrock());
        table.rawset("biomeSize", cfg.biomeSize());
    }

    private static void putSpawnPoint(@NotNull ILuaTable table,
                                      @NotNull DimensionConfig cfg,
                                      @Nullable DimensionServiceImpl.SpawnPoint spawnOverride) {
        if (cfg.spawnX() != null && cfg.spawnZ() != null) {
            table.rawset("spawnX", cfg.spawnX());
            table.rawset("spawnZ", cfg.spawnZ());
        }
        if (spawnOverride != null) {
            table.rawset("spawnX", spawnOverride.x());
            table.rawset("spawnZ", spawnOverride.z());
        }
    }

    private static void putCapabilities(@NotNull ILuaTable table, @NotNull CapabilitySnapshot capabilities) {
        table.rawset("hasTerrainGenerator", capabilities.hasTerrainGenerator());
        table.rawset("hasBiomeProvider", capabilities.hasBiomeProvider());
        table.rawset("hasBlockPicker", capabilities.hasBlockPicker());
        table.rawset("terrainMode", capabilities.terrainMode().name().toLowerCase(Locale.ROOT));
        table.rawset("hasChunkTerrain", capabilities.hasChunkTerrain());
        table.rawset("hasBiomeBatch", capabilities.hasBiomeBatch());
        table.rawset("hasTerrainSpec", capabilities.hasTerrainSpec());
        table.rawset("hasCaveSpec", capabilities.hasCaveSpec());
    }

    private static void putEcologyTables(@NotNull ILuaEngine engine,
                                         @NotNull ILuaTable table,
                                         @NotNull DimensionConfig cfg,
                                         @NotNull Map<String, String> portals) {
        ILuaTable biomesTable = engine.createTable();
        for (int i = 0; i < cfg.biomes().size(); i++) {
            DimensionConfig.BiomeEntry entry = cfg.biomes().get(i);
            ILuaTable row = engine.createTable();
            row.rawset("id", entry.id());
            row.rawset(WEIGHT_KEY, entry.weight());
            biomesTable.rawset(i + 1, row);
        }
        table.rawset("biomes", biomesTable);

        ILuaTable spawnTable = engine.createTable();
        for (int i = 0; i < cfg.spawnEntities().size(); i++) {
            DimensionConfig.SpawnEntry entry = cfg.spawnEntities().get(i);
            ILuaTable row = engine.createTable();
            row.rawset("entity", entry.entity());
            row.rawset(WEIGHT_KEY, entry.weight());
            row.rawset("minGroup", entry.minGroup());
            row.rawset("maxGroup", entry.maxGroup());
            spawnTable.rawset(i + 1, row);
        }
        table.rawset("spawnEntities", spawnTable);

        ILuaTable portalsTable = engine.createTable();
        for (Map.Entry<String, String> portal : portals.entrySet()) {
            if (portal.getValue().equals(cfg.id())) {
                portalsTable.rawset(portal.getKey(), portal.getValue());
            }
        }
        table.rawset("portals", portalsTable);
    }
}

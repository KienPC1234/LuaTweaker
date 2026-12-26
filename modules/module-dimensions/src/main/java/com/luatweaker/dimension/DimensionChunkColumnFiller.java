package com.luatweaker.dimension;

import com.luatweaker.api.vm.ILuaTable;
import org.jetbrains.annotations.NotNull;

/**
 * Fills the 256 columns of a chunk through the active terrain pipeline (spec, chunk callback,
 * or legacy) and computes clamped in-chunk slopes.
 */
final class DimensionChunkColumnFiller {

    record ChunkColumns(@NotNull int[] heights, @NotNull String[] surfaces,
                        @NotNull float[] slopes) {}

    private DimensionChunkColumnFiller() {
    }

    @NotNull
    static ChunkColumns sampleChunkColumns(@NotNull DimensionServiceImpl service,
                                           @NotNull DimensionConfig cfg,
                                           int chunkX, int chunkZ) {
        int[] heights = new int[DimensionServiceImpl.CHUNK_COLUMNS];
        String[] surfaces = new String[DimensionServiceImpl.CHUNK_COLUMNS];
        float[] slopes;
        DimensionServiceImpl.TerrainMode mode = service.getTerrainMode(cfg.id());

        if (mode == DimensionServiceImpl.TerrainMode.SPEC) {
            slopes = fillSpecColumns(service, cfg, chunkX, chunkZ, heights, surfaces);
        } else if (mode == DimensionServiceImpl.TerrainMode.CHUNK) {
            slopes = fillChunkCallbackColumns(service, cfg, chunkX, chunkZ, heights, surfaces);
        } else {
            fillLegacyColumns(service, cfg, chunkX, chunkZ, heights, surfaces, cfg.minHeight());
            slopes = inChunkSlopes(heights);
        }
        return new ChunkColumns(heights, surfaces, slopes);
    }

    @NotNull
    static TerrainSampler requireTerrainSampler(@NotNull DimensionServiceImpl service,
                                                @NotNull String dimensionId) {
        TerrainSampler sampler = service.createTerrainSampler(dimensionId);
        if (sampler == null) {
            throw new IllegalStateException(DimensionServiceImpl.DIMENSION_PREFIX + dimensionId
                    + "' is in spec mode but has no terrain spec");
        }
        return sampler;
    }

    @NotNull
    private static float[] fillSpecColumns(@NotNull DimensionServiceImpl service,
                                           @NotNull DimensionConfig cfg,
                                           int chunkX, int chunkZ,
                                           @NotNull int[] heights,
                                           @NotNull String... surfaces) {
        int minY = cfg.minHeight();
        int maxY = cfg.maxHeight();
        TerrainSampler sampler = requireTerrainSampler(service, cfg.id());
        if (sampler.hasDensity()) {
            fillDensityColumns(sampler, cfg, chunkX, chunkZ, heights, surfaces, minY, maxY);
            return inChunkSlopes(heights);
        }
        int[] rawHeights = new int[DimensionServiceImpl.CHUNK_COLUMNS];
        float[] slopes = new float[DimensionServiceImpl.CHUNK_COLUMNS];
        sampler.sampleChunk(chunkX, chunkZ, rawHeights, slopes);
        for (int i = 0; i < DimensionServiceImpl.CHUNK_COLUMNS; i++) {
            int top = TerrainColumn.clampHeight(rawHeights[i], minY, maxY);
            heights[i] = top;
            if (top > minY) {
                surfaces[i] = surfaceFor(sampler, cfg, top, slopes[i]);
            }
        }
        return slopes;
    }

    private static void fillDensityColumns(@NotNull TerrainSampler sampler,
                                           @NotNull DimensionConfig cfg,
                                           int chunkX, int chunkZ,
                                           @NotNull int[] heights,
                                           @NotNull String[] surfaces,
                                           int minY, int maxY) {
        DensityField field = sampler.sampleDensity(chunkX, chunkZ, minY, maxY);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = z * 16 + x;
                int top = TerrainColumn.clampHeight(field.topSolid(x, z), minY, maxY);
                heights[i] = top;
                if (top > minY) {
                    surfaces[i] = surfaceFor(sampler, cfg, top, 0.0);
                }
            }
        }
    }

    @NotNull
    private static float[] fillChunkCallbackColumns(@NotNull DimensionServiceImpl service,
                                                    @NotNull DimensionConfig cfg,
                                                    int chunkX, int chunkZ,
                                                    @NotNull int[] heights,
                                                    @NotNull String... surfaces) {
        int minY = cfg.minHeight();
        int maxY = cfg.maxHeight();
        DimensionServiceImpl.ChunkTerrainResult result = service.computeChunkTerrain(cfg.id(), chunkX, chunkZ);
        for (int i = 0; i < DimensionServiceImpl.CHUNK_COLUMNS; i++) {
            int top = TerrainColumn.clampHeight(result.heights()[i], minY, maxY);
            heights[i] = top;
            if (top > minY) {
                surfaces[i] = result.surfaces()[i];
            }
        }
        return inChunkSlopes(heights);
    }

    private static void fillLegacyColumns(@NotNull DimensionServiceImpl service,
                                          @NotNull DimensionConfig cfg,
                                          int chunkX, int chunkZ,
                                          @NotNull int[] heights,
                                          @NotNull String[] surfaces,
                                          int minY) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                DimensionServiceImpl.SurfaceResult surface = service.computeSurface(
                        cfg.id(), chunkX * 16 + x, chunkZ * 16 + z, cfg.seaLevel());
                int top = TerrainColumn.clampHeight(surface.height(), minY, cfg.maxHeight());
                heights[z * 16 + x] = top;
                if (top > minY) {
                    surfaces[z * 16 + x] = surface.blockId();
                }
            }
        }
    }

    static void copyColumnTables(@NotNull ChunkColumns columns,
                                 @NotNull ILuaTable heightsTable,
                                 @NotNull ILuaTable surfacesTable,
                                 @NotNull ILuaTable slopesTable) {
        for (int i = 0; i < DimensionServiceImpl.CHUNK_COLUMNS; i++) {
            heightsTable.rawset(i + 1, columns.heights()[i]);
            slopesTable.rawset(i + 1, columns.slopes()[i]);
            if (columns.surfaces()[i] != null) {
                surfacesTable.rawset(i + 1, columns.surfaces()[i]);
            }
        }
    }

    @NotNull
    private static String surfaceFor(@NotNull TerrainSampler sampler, @NotNull DimensionConfig cfg,
                                     int y, double slope) {
        String rule = sampler.surfaceBlockAt(0, y, slope);
        return rule != null ? rule : cfg.surfaceBlock();
    }

    @NotNull
    static float[] inChunkSlopes(@NotNull int... heights) {
        float[] slopes = new float[DimensionServiceImpl.CHUNK_COLUMNS];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int left = heights[z * 16 + Math.max(0, x - 1)];
                int right = heights[z * 16 + Math.min(15, x + 1)];
                int down = heights[Math.max(0, z - 1) * 16 + x];
                int up = heights[Math.min(15, z + 1) * 16 + x];
                slopes[z * 16 + x] = (float) Math.max(
                        Math.abs((right - left) * 0.5), Math.abs((up - down) * 0.5));
            }
        }
        return slopes;
    }

    static int columnIndex(int x, int z) {
        return Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16);
    }
}

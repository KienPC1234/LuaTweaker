package com.luatweaker.dimension;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.dimension.DimensionChunkColumnFiller.ChunkColumns;
import com.luatweaker.dimension.DimensionServiceImpl.TerrainMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.OptionalDouble;

/**
 * Column, slope, chunk-preview, and surface-search queries over a dimension's active
 * terrain pipeline (delegating chunk column filling to {@link DimensionChunkColumnFiller}).
 */
final class DimensionColumnSampler {

    private final DimensionServiceImpl service;
    private final ILuaEngine engine;

    DimensionColumnSampler(@NotNull DimensionServiceImpl service, @NotNull ILuaEngine engine) {
        this.service = service;
        this.engine = engine;
    }

    int getColumnHeight(@NotNull DimensionConfig cfg, int x, int z) {
        String dimensionId = cfg.id();
        TerrainMode mode = service.getTerrainMode(dimensionId);
        if (mode == TerrainMode.SPEC) {
            TerrainSampler sampler = DimensionChunkColumnFiller.requireTerrainSampler(service, dimensionId);
            if (sampler.hasDensity()) {
                DensityField field = sampler.sampleDensity(
                        Math.floorDiv(x, 16), Math.floorDiv(z, 16), cfg.minHeight(), cfg.maxHeight());
                return TerrainColumn.clampHeight(
                        field.topSolid(Math.floorMod(x, 16), Math.floorMod(z, 16)),
                        cfg.minHeight(), cfg.maxHeight());
            }
            return TerrainColumn.clampHeight(sampler.heightAt(x, z), cfg.minHeight(), cfg.maxHeight());
        }
        if (mode == TerrainMode.CHUNK) {
            DimensionServiceImpl.ChunkTerrainResult result = service.computeChunkTerrain(
                    dimensionId, Math.floorDiv(x, 16), Math.floorDiv(z, 16));
            return TerrainColumn.clampHeight(
                    result.heights()[DimensionChunkColumnFiller.columnIndex(x, z)],
                    cfg.minHeight(), cfg.maxHeight());
        }
        return TerrainColumn.clampHeight(
                service.computeSurface(dimensionId, x, z, cfg.seaLevel()).height(),
                cfg.minHeight(), cfg.maxHeight());
    }

    @Nullable
    String getSurfaceBlock(@NotNull DimensionConfig cfg, int x, int z) {
        String dimensionId = cfg.id();
        TerrainMode mode = service.getTerrainMode(dimensionId);
        if (mode == TerrainMode.SPEC) {
            return surfaceBlockSpec(cfg, x, z);
        }
        if (mode == TerrainMode.CHUNK) {
            return surfaceBlockChunk(cfg, x, z);
        }
        DimensionServiceImpl.SurfaceResult surface = service.computeSurface(dimensionId, x, z, cfg.seaLevel());
        int top = TerrainColumn.clampHeight(surface.height(), cfg.minHeight(), cfg.maxHeight());
        return top <= cfg.minHeight() ? null : surface.blockId();
    }

    double getSlope(@NotNull DimensionConfig cfg, int x, int z) {
        if (service.getTerrainMode(cfg.id()) == TerrainMode.SPEC) {
            OptionalDouble slope = specSlope(cfg, x, z);
            if (slope.isPresent()) {
                return slope.getAsDouble();
            }
        }
        int center = getColumnHeight(cfg, x, z);
        if (center <= cfg.minHeight()) {
            return 0.0;
        }
        int left = getColumnHeight(cfg, x - 1, z);
        int right = getColumnHeight(cfg, x + 1, z);
        int down = getColumnHeight(cfg, x, z - 1);
        int up = getColumnHeight(cfg, x, z + 1);
        return Math.max(Math.abs((right - left) * 0.5), Math.abs((up - down) * 0.5));
    }

    @NotNull
    String getBiomeAt(@NotNull DimensionConfig cfg, int x, int z) {
        String dimensionId = cfg.id();
        if (service.hasBiomeBatch(dimensionId)) {
            String[] batch = service.computeBiomeBatch(
                    dimensionId, Math.floorDiv(x, 16), Math.floorDiv(z, 16));
            int index = Math.floorMod(z, 16) / 4 * 4 + Math.floorMod(x, 16) / 4;
            if (index < batch.length && batch[index] != null) {
                return batch[index];
            }
        }
        String biome = service.computeBiomeId(dimensionId, x, z);
        if (biome == null) {
            throw new IllegalStateException(DimensionServiceImpl.DIMENSION_PREFIX + dimensionId
                    + "' has no biomes; configure biomes in Dimensions:Create");
        }
        return biome;
    }

    @NotNull
    ILuaTable previewChunk(@NotNull DimensionConfig cfg, int chunkX, int chunkZ) {
        String dimensionId = cfg.id();
        ChunkColumns columns = DimensionChunkColumnFiller.sampleChunkColumns(service, cfg, chunkX, chunkZ);

        ILuaTable heightsTable = engine.createTable();
        ILuaTable surfacesTable = engine.createTable();
        ILuaTable slopesTable = engine.createTable();
        DimensionChunkColumnFiller.copyColumnTables(columns, heightsTable, surfacesTable, slopesTable);

        ILuaTable biomesTable = engine.createTable();
        String[] batch = service.hasBiomeBatch(dimensionId)
                ? service.computeBiomeBatch(dimensionId, chunkX, chunkZ) : new String[0];
        copyBiomeQuart(dimensionId, chunkX, chunkZ, batch, biomesTable);

        ILuaTable out = engine.createTable();
        out.rawset("chunkX", chunkX);
        out.rawset("chunkZ", chunkZ);
        out.rawset("heights", heightsTable);
        out.rawset("surfaces", surfacesTable);
        out.rawset("slopes", slopesTable);
        out.rawset("biomes", biomesTable);
        return out;
    }

    @Nullable
    ILuaTable findSurface(@NotNull DimensionConfig cfg, int x, int z, int radius) {
        if (radius < 0 || radius > DimensionServiceImpl.MAX_SURFACE_SEARCH) {
            throw new IllegalArgumentException("findSurface radius must be between 0 and "
                    + DimensionServiceImpl.MAX_SURFACE_SEARCH + ", got: " + radius);
        }
        TerrainSpec spec = service.getTerrainSpec(cfg.id());
        int seaLevel = spec != null && spec.seaLevel() != null ? spec.seaLevel() : cfg.seaLevel();
        boolean waterEnabled = spec == null || spec.water();

        DimensionSurfaceFinder.SearchRequest request = new DimensionSurfaceFinder.SearchRequest(
                x, z, radius, cfg.minHeight(), seaLevel, waterEnabled);
        DimensionSurfaceFinder.SurfaceHit hit = DimensionSurfaceFinder.findNearest(request, (cx, cz) -> {
            ChunkColumns columns = DimensionChunkColumnFiller.sampleChunkColumns(service, cfg, cx, cz);
            return new DimensionSurfaceFinder.ChunkSample(columns.heights(), columns.surfaces());
        });
        if (hit == null) {
            return null;
        }

        ILuaTable out = engine.createTable();
        out.rawset("x", hit.x());
        out.rawset("y", hit.y());
        out.rawset("z", hit.z());
        out.rawset("block", hit.block());
        out.rawset("biome", getBiomeAt(cfg, hit.x(), hit.z()));
        return out;
    }

    @Nullable
    private String surfaceBlockSpec(@NotNull DimensionConfig cfg, int x, int z) {
        TerrainSampler sampler = DimensionChunkColumnFiller.requireTerrainSampler(service, cfg.id());
        if (sampler.hasDensity()) {
            ChunkColumns columns = DimensionChunkColumnFiller.sampleChunkColumns(
                    service, cfg, Math.floorDiv(x, 16), Math.floorDiv(z, 16));
            int index = DimensionChunkColumnFiller.columnIndex(x, z);
            return columns.heights()[index] <= cfg.minHeight() ? null : columns.surfaces()[index];
        }
        int height = TerrainColumn.clampHeight(sampler.heightAt(x, z), cfg.minHeight(), cfg.maxHeight());
        if (height <= cfg.minHeight()) {
            return null;
        }
        String rule = sampler.surfaceBlockAt(0, height, getSlope(cfg, x, z));
        return rule != null ? rule : cfg.surfaceBlock();
    }

    @Nullable
    private String surfaceBlockChunk(@NotNull DimensionConfig cfg, int x, int z) {
        DimensionServiceImpl.ChunkTerrainResult result = service.computeChunkTerrain(
                cfg.id(), Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        int index = DimensionChunkColumnFiller.columnIndex(x, z);
        int top = TerrainColumn.clampHeight(result.heights()[index], cfg.minHeight(), cfg.maxHeight());
        return top <= cfg.minHeight() ? null : result.surfaces()[index];
    }

    @NotNull
    private OptionalDouble specSlope(@NotNull DimensionConfig cfg, int x, int z) {
        TerrainSampler sampler = service.createTerrainSampler(cfg.id());
        if (sampler == null || !sampler.hasDensity()) {
            return OptionalDouble.empty();
        }
        DensityField field = sampler.sampleDensity(
                Math.floorDiv(x, 16), Math.floorDiv(z, 16), cfg.minHeight(), cfg.maxHeight());
        int localX = Math.floorMod(x, 16);
        int localZ = Math.floorMod(z, 16);
        int center = field.topSolid(localX, localZ);
        if (center <= cfg.minHeight()) {
            return OptionalDouble.of(0.0);
        }
        int left = field.topSolid(Math.max(0, localX - 1), localZ);
        int right = field.topSolid(Math.min(15, localX + 1), localZ);
        int down = field.topSolid(localX, Math.max(0, localZ - 1));
        int up = field.topSolid(localX, Math.min(15, localZ + 1));
        return OptionalDouble.of(
                Math.max(Math.abs((right - left) * 0.5), Math.abs((up - down) * 0.5)));
    }

    private void copyBiomeQuart(@NotNull String dimensionId, int chunkX, int chunkZ,
                                @NotNull String[] batch, @NotNull ILuaTable biomesTable) {
        int baseX = chunkX * 16;
        int baseZ = chunkZ * 16;
        for (int qz = 0; qz < 4; qz++) {
            for (int qx = 0; qx < 4; qx++) {
                int index = qz * 4 + qx;
                String biome = index < batch.length ? batch[index] : null;
                if (biome == null) {
                    biome = service.computeBiomeId(dimensionId, baseX + qx * 4, baseZ + qz * 4);
                }
                if (biome != null) {
                    biomesTable.rawset(index + 1, biome);
                }
            }
        }
    }
}

package com.luatweaker.dimension;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Searches concentric chunk rings around a world coordinate to find the nearest
 * buildable surface column above minimum height (and sea level when water fill is active).
 */
final class DimensionSurfaceFinder {

    private static final int CHUNK_SIZE = 16;

    private DimensionSurfaceFinder() {
    }

    /** Nearest buildable column hit, or {@code null} when no ring produced a candidate. */
    record SurfaceHit(int x, int y, int z, @NotNull String block) {
    }

    /** Parameters describing a surface search request. */
    record SearchRequest(int x, int z, int radius, int minHeight, int seaLevel, boolean fillsWater) {
    }

    /** Sampled column arrays for one chunk. */
    record ChunkSample(@NotNull int[] heights, @NotNull String[] surfaces) {
    }

    @FunctionalInterface
    interface ChunkSampler {
        @NotNull ChunkSample sample(int chunkX, int chunkZ);
    }

    @Nullable
    static SurfaceHit findNearest(@NotNull SearchRequest request, @NotNull ChunkSampler sampler) {
        int chunkRadius = (request.radius() + CHUNK_SIZE - 1) / CHUNK_SIZE;
        int centerChunkX = Math.floorDiv(request.x(), CHUNK_SIZE);
        int centerChunkZ = Math.floorDiv(request.z(), CHUNK_SIZE);

        SurfaceHit best = null;
        long bestDistance = Long.MAX_VALUE;
        for (int ring = 0; ring <= chunkRadius; ring++) {
            long minRingDistance = Math.max(0L, (long) ring * CHUNK_SIZE - (CHUNK_SIZE - 1));
            if (best != null && minRingDistance * minRingDistance > bestDistance) {
                break;
            }
            SurfaceHit hit = scanRing(request, sampler, centerChunkX, centerChunkZ, ring, bestDistance);
            if (hit == null) {
                continue;
            }
            long distance = distanceSq(request.x(), request.z(), hit.x(), hit.z());
            if (distance < bestDistance) {
                best = hit;
                bestDistance = distance;
            }
        }
        return best;
    }

    @Nullable
    private static SurfaceHit scanRing(@NotNull SearchRequest request,
                                       @NotNull ChunkSampler sampler,
                                       int centerChunkX,
                                       int centerChunkZ,
                                       int ring,
                                       long initialBestDistance) {
        long maxDistance = (long) request.radius() * request.radius();
        long bestDistance = initialBestDistance;
        Optional<SurfaceHit> best = Optional.empty();
        for (int cx = centerChunkX - ring; cx <= centerChunkX + ring; cx++) {
            for (int cz = centerChunkZ - ring; cz <= centerChunkZ + ring; cz++) {
                if (Math.max(Math.abs(cx - centerChunkX), Math.abs(cz - centerChunkZ)) != ring) {
                    continue;
                }
                ChunkSample columns = sampler.sample(cx, cz);
                Optional<SurfaceHit> hit = scanChunkBest(
                        request, columns, cx, cz, maxDistance, bestDistance);
                if (hit.isPresent()) {
                    best = hit;
                    bestDistance = distanceSq(request.x(), request.z(), hit.get().x(), hit.get().z());
                }
            }
        }
        return best.orElse(null);
    }

    private static @NotNull Optional<SurfaceHit> scanChunkBest(@NotNull SearchRequest request,
                                                               @NotNull ChunkSample columns,
                                                               int chunkX,
                                                               int chunkZ,
                                                               long maxDistance,
                                                               long bestDistance) {
        Optional<SurfaceHit> best = Optional.empty();
        long nearest = bestDistance;
        for (int lz = 0; lz < CHUNK_SIZE; lz++) {
            for (int lx = 0; lx < CHUNK_SIZE; lx++) {
                int worldX = chunkX * CHUNK_SIZE + lx;
                int worldZ = chunkZ * CHUNK_SIZE + lz;
                long distance = distanceSq(request.x(), request.z(), worldX, worldZ);
                if (distance > maxDistance || distance >= nearest) {
                    continue;
                }
                SurfaceHit hit = checkColumn(request, columns, lx, lz, worldX, worldZ);
                if (hit != null) {
                    best = Optional.of(hit);
                    nearest = distance;
                }
            }
        }
        return best;
    }

    @Nullable
    private static SurfaceHit checkColumn(@NotNull SearchRequest request,
                                          @NotNull ChunkSample columns,
                                          int lx,
                                          int lz,
                                          int worldX,
                                          int worldZ) {
        int index = lz * CHUNK_SIZE + lx;
        int height = columns.heights()[index];
        if (height <= request.minHeight()) {
            return null;
        }
        if (request.fillsWater() && height < request.seaLevel()) {
            return null;
        }
        String block = columns.surfaces()[index];
        if (block == null) {
            return null;
        }
        return new SurfaceHit(worldX, height, worldZ, block);
    }

    private static long distanceSq(int originX, int originZ, int targetX, int targetZ) {
        long dx = targetX - originX;
        long dz = targetZ - originZ;
        return dx * dx + dz * dz;
    }
}

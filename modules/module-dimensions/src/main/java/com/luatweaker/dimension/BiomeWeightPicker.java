package com.luatweaker.dimension;

import org.jetbrains.annotations.NotNull;

/**
 * Deterministic weighted biome pick shared by the dimension service and the
 * biome source. Columns are grouped into {@code cellSize} blocks so biomes form
 * regions instead of per-column speckle.
 */
public final class BiomeWeightPicker {

    private static final long CELL_X_SALT = 0x9E3779B97F4A7C15L;
    private static final long CELL_Z_SALT = 0xBF58476D1CE4E5B9L;
    private static final long POSITIVE_MASK = 0x7FFFFFFFFFFFFFFFL;

    private BiomeWeightPicker() {
    }

    /**
     * Picks a biome index for column {@code (x, z)} from non-empty weights.
     * Negative or zero weights are treated as 0 by the remainder loop; at least
     * one positive weight keeps the selection distribution meaningful.
     */
    public static int pickIndex(int x, int z, int cellSize, @NotNull int... weights) {
        if (weights.length == 0) {
            throw new IllegalArgumentException("Biome weights must not be empty");
        }
        int cellX = Math.floorDiv(x, cellSize);
        int cellZ = Math.floorDiv(z, cellSize);
        long hash = (cellX * CELL_X_SALT) ^ (cellZ * CELL_Z_SALT);
        hash ^= hash >>> 32;
        int total = 0;
        for (int weight : weights) {
            total += weight;
        }
        int roll = (int) ((hash & POSITIVE_MASK) % Math.max(1, total));
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) {
                return i;
            }
        }
        return 0;
    }
}

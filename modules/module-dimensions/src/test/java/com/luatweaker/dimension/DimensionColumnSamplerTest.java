package com.luatweaker.dimension;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit tests for pure chunk indexing and slope math in {@link DimensionChunkColumnFiller}. */
class DimensionColumnSamplerTest {

    @Test
    void columnIndexWrapsNegativeCoordinates() {
        assertEquals(255, DimensionChunkColumnFiller.columnIndex(-1, -1),
                "(-1, -1) must map to the last column of the negative chunk");
    }

    @Test
    void inChunkSlopesReturnsZeroForFlatTerrain() {
        int[] flat = new int[DimensionServiceImpl.CHUNK_COLUMNS];
        for (int i = 0; i < flat.length; i++) {
            flat[i] = 64;
        }
        float[] slopes = DimensionChunkColumnFiller.inChunkSlopes(flat);
        assertEquals(0.0F, slopes[8 * 16 + 8], "flat terrain must report zero slope");
    }

    @Test
    void inChunkSlopesMeasuresCentralDifferenceAlongX() {
        int[] ramp = new int[DimensionServiceImpl.CHUNK_COLUMNS];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                ramp[z * 16 + x] = x * 2;
            }
        }
        float[] slopes = DimensionChunkColumnFiller.inChunkSlopes(ramp);
        assertEquals(2.0F, slopes[8 * 16 + 8],
                "central difference of a 2-blocks-per-block X ramp must be 2.0");
    }
}

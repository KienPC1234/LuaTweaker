package com.luatweaker.dimension;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies concentric chunk ring surface search behavior.
 */
class DimensionSurfaceFinderTest {

    private static final String GRASS = "minecraft:grass_block";

    private static DimensionSurfaceFinder.ChunkSample flatSample(int height, String block) {
        int[] heights = new int[256];
        String[] blocks = new String[256];
        Arrays.fill(heights, height);
        Arrays.fill(blocks, block);
        return new DimensionSurfaceFinder.ChunkSample(heights, blocks);
    }

    @Test
    void findNearestReturnsOriginColumnWhenValidAndAboveSeaLevel() {
        DimensionSurfaceFinder.SearchRequest request =
                new DimensionSurfaceFinder.SearchRequest(4, 7, 16, -64, 62, true);

        DimensionSurfaceFinder.SurfaceHit hit =
                DimensionSurfaceFinder.findNearest(request, (cx, cz) -> flatSample(70, GRASS));

        assertEquals(new DimensionSurfaceFinder.SurfaceHit(4, 70, 7, GRASS), hit,
                "a valid origin column above sea level must be returned immediately");
    }

    @Test
    void findNearestSkipsUnderwaterColumnsWhenWaterFillEnabled() {
        DimensionSurfaceFinder.SearchRequest request =
                new DimensionSurfaceFinder.SearchRequest(0, 0, 16, -64, 62, true);

        DimensionSurfaceFinder.SurfaceHit hit =
                DimensionSurfaceFinder.findNearest(request, (cx, cz) -> flatSample(50, "minecraft:sand"));

        assertNull(hit,
                "columns below sea level must be rejected when water fill is active");
    }

    @Test
    void findNearestReturnsNearestDryColumnWithinRadius() {
        DimensionSurfaceFinder.SearchRequest request =
                new DimensionSurfaceFinder.SearchRequest(0, 0, 16, -64, 62, true);

        DimensionSurfaceFinder.SurfaceHit hit = DimensionSurfaceFinder.findNearest(request, (cx, cz) -> {
            DimensionSurfaceFinder.ChunkSample sample = flatSample(50, "minecraft:sand");
            if (cx == 0 && cz == 0) {
                sample.heights()[3 * 16 + 4] = 68;
                sample.surfaces()[3 * 16 + 4] = "minecraft:stone";
                sample.heights()[1 * 16 + 2] = 65;
                sample.surfaces()[1 * 16 + 2] = GRASS;
            }
            return sample;
        });

        assertEquals(new DimensionSurfaceFinder.SurfaceHit(2, 65, 1, GRASS), hit,
                "surface search must pick the closest valid column in the ring");
    }

    @Test
    void findNearestComparesDistanceAcrossChunkRings() {
        DimensionSurfaceFinder.SearchRequest request =
                new DimensionSurfaceFinder.SearchRequest(0, 0, 32, -64, 62, true);
        int farCorner = 15 * 16 + 15;

        DimensionSurfaceFinder.SurfaceHit hit = DimensionSurfaceFinder.findNearest(request, (cx, cz) -> {
            DimensionSurfaceFinder.ChunkSample sample = flatSample(50, "minecraft:sand");
            if (cx == 0 && cz == 0) {
                sample.heights()[farCorner] = 70;
                sample.surfaces()[farCorner] = GRASS;
            } else if (cx == 0 && cz == 1) {
                int nearEdge = 0;
                sample.heights()[nearEdge] = 68;
                sample.surfaces()[nearEdge] = "minecraft:stone";
            }
            return sample;
        });

        assertEquals(new DimensionSurfaceFinder.SurfaceHit(0, 68, 16, "minecraft:stone"), hit,
                "a closer column in an outer chunk ring must beat a farther corner in the origin chunk");
    }
}

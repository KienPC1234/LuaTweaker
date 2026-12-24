package com.luatweaker.dimension;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Deterministic weighted biome selection shared by the service and biome source. */
class BiomeWeightPickerTest {

    @Test
    void selectionIsDeterministicForTheSameCell() {
        int[] weights = { 1, 3, 2 };
        int first = BiomeWeightPicker.pickIndex(120, -40, 16, weights);
        int second = BiomeWeightPicker.pickIndex(120, -40, 16, weights);

        Assertions.assertAll("the same column must always pick the same biome",
                () -> Assertions.assertEquals(first, second, "repeated calls must agree"),
                () -> Assertions.assertTrue(first >= 0 && first < weights.length,
                        "the picked index must be valid"));
    }

    @Test
    void zeroWeightBiomesAreNeverPicked() {
        int picked = BiomeWeightPicker.pickIndex(7, 9, 8, 5, 0, 0);

        Assertions.assertEquals(0, picked,
                "a biome with zero weight must not be selected when another weight is positive");
    }

    @Test
    void emptyWeightsFailLoudly() {
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> BiomeWeightPicker.pickIndex(0, 0, 16),
                "missing biome weights must throw instead of silently picking index 0");
    }
}

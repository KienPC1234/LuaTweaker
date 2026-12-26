package com.luatweaker.fabric.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies Fabric camera angle and FOV delta combination logic.
 */
class FabricCameraEffectsTest {

    @Test
    void combineAnglesReturnsNullWhenBothDeltasAreNull() {
        assertNull(
                FabricCameraEffects.combineAngles(null, (float[]) null),
                "null shader and shake deltas must return null so the camera is untouched");
    }

    @Test
    void combineAnglesReturnsNullWhenOnlyFovDeltaIsNonZero() {
        assertNull(
                FabricCameraEffects.combineAngles(new float[]{0.0f, 0.0f, 0.0f, 5.0f}, 0.0f, 0.0f, 0.0f),
                "zero angle offsets must return null even when FOV delta is non-zero");
    }

    @Test
    void combineAnglesSumsShaderAndShakeOffsets() {
        float[] combined = FabricCameraEffects.combineAngles(
                new float[]{1.5f, -2.0f, 0.5f, 10.0f},
                0.5f, 3.0f, -1.5f);

        assertArrayEquals(
                new float[]{2.0f, 1.0f, -1.0f},
                combined,
                1e-5f,
                "shader and shake angle offsets must sum component-wise");
    }

    @Test
    void applyFovDeltaLeavesBaseFovUnchangedWhenNull() {
        assertEquals(70.0, FabricCameraEffects.applyFovDelta(70.0, (float[]) null), 1e-6,
                "null shader delta must leave base FOV unchanged");
    }

    @Test
    void applyFovDeltaLeavesBaseFovUnchangedWhenArrayTooShort() {
        assertEquals(70.0, FabricCameraEffects.applyFovDelta(70.0, 1.0f, 2.0f, 3.0f), 1e-6,
                "short shader delta without FOV entry must leave base FOV unchanged");
    }

    @Test
    void applyFovDeltaAddsFourthComponentWhenPresent() {
        assertEquals(82.5, FabricCameraEffects.applyFovDelta(70.0, 0.0f, 0.0f, 0.0f, 12.5f), 1e-6,
                "fourth shader delta component must be added to base FOV");
    }
}

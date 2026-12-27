package com.luatweaker.common.client;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Menu slot geometry converts GUI-scaled vanilla cells into ImGui display coordinates. */
class ImGuiSlotGeometryTest {

    private static final double DELTA = 1e-6;
    private static final int LEFT = 100;
    private static final int TOP = 40;
    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 18;
    private static final double SCALE = 2.0;

    @Test
    void slotBoundsScalePositionAndSize() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleSlotBounds(LEFT, TOP, SLOT_X, SLOT_Y, SCALE, 3);

        assertEquals(Map.of("index", 3, "x", 216.0, "y", 116.0, "width", 32.0, "height", 32.0), bounds,
                "slot bounds must scale origin and the 16px cell by guiScale");
    }

    @Test
    void slotBoundsFallBackToUnitScale() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleSlotBounds(LEFT, TOP, SLOT_X, SLOT_Y, 0.0, 1);

        assertEquals(16.0, (double) bounds.get("width"), DELTA,
                "non-positive guiScale must fall back to 1.0");
    }

    @Test
    void pointInsideSlotIsDetected() {
        assertTrue(ImGuiDrawHelper.slotContainsPoint(230.0, 130.0, LEFT, TOP, SLOT_X, SLOT_Y, SCALE),
                "a point inside the scaled slot rectangle must resolve to that slot");
    }

    @Test
    void pointOutsideSlotIsRejected() {
        assertFalse(ImGuiDrawHelper.slotContainsPoint(215.0, 130.0, LEFT, TOP, SLOT_X, SLOT_Y, SCALE),
                "a point left of the scaled slot rectangle must not resolve to that slot");
    }

    @Test
    void containerBoundsIncludeTitle() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(
                LEFT, TOP, 176, 166, SCALE, "CustomContainerScreen", "Arcane Storage");

        assertEquals("Arcane Storage", bounds.get("title"),
                "container bounds must expose the screen title so panels can target one block UI");
    }
}

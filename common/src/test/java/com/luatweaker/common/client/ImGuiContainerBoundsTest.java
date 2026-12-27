package com.luatweaker.common.client;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImGuiContainerBoundsTest {

    private static final String INVENTORY_SCREEN = "InventoryScreen";
    private static final double DELTA = 1e-6;

    @Test
    void scalesOriginXByGuiScale() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(100, 40, 176, 166, 2.0, INVENTORY_SCREEN);
        assertEquals(200.0, (double) bounds.get("x"), DELTA, "x should scale by guiScale");
    }

    @Test
    void scalesOriginYByGuiScale() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(100, 40, 176, 166, 2.0, INVENTORY_SCREEN);
        assertEquals(80.0, (double) bounds.get("y"), DELTA, "y should scale by guiScale");
    }

    @Test
    void scalesWidthByGuiScale() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(100, 40, 176, 166, 3.0, INVENTORY_SCREEN);
        assertEquals(528.0, (double) bounds.get("width"), DELTA, "width should scale by guiScale");
    }

    @Test
    void scalesHeightByGuiScale() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(100, 40, 176, 166, 3.0, INVENTORY_SCREEN);
        assertEquals(498.0, (double) bounds.get("height"), DELTA, "height should scale by guiScale");
    }

    @Test
    void preservesScreenClassName() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(10, 20, 176, 166, 1.0, INVENTORY_SCREEN);
        assertEquals(INVENTORY_SCREEN, bounds.get("screenClass"), "screenClass should be preserved verbatim");
    }

    @Test
    void fallsBackToUnitScaleWhenNonPositive() {
        Map<String, Object> bounds = ImGuiDrawHelper.scaleContainerBounds(50, 25, 176, 166, 0.0, INVENTORY_SCREEN);
        assertEquals(50.0, (double) bounds.get("x"), DELTA, "non-positive guiScale should fall back to 1.0");
    }
}

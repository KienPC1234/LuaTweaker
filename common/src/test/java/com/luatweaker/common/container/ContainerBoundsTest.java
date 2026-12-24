package com.luatweaker.common.container;

import com.luatweaker.api.content.MachineBarSpec;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Verifies container widget and label bounds clamping inside the 176px beveled panel. */
class ContainerBoundsTest {

    private static final int PANEL_W = ContainerLayout.PANEL_WIDTH;
    private static final int PANEL_H = ContainerLayout.imageHeight(3);

    @Test
    void clampsOverflowingWidgetRightEdgeInsideBeveledBorder() {
        int clampedX = ContainerBounds.clampX(150, 48, PANEL_W);

        Assertions.assertEquals(PANEL_W - ContainerBounds.INNER_INSET - 48, clampedX,
                "a widget extending past 170px must shift left inside the beveled frame");
    }

    @Test
    void clampsNegativeCoordinatesToInnerInset() {
        int clampedX = ContainerBounds.clampX(-12, 20, PANEL_W);
        int clampedY = ContainerBounds.clampY(-8, 20, PANEL_H);

        Assertions.assertTrue(clampedX == ContainerBounds.INNER_INSET && clampedY == ContainerBounds.INNER_INSET,
                "negative widget offsets must clamp to the 6px inner frame inset");
    }

    @Test
    void clampsOversizedDimensionsToInteriorSpan() {
        int clampedW = ContainerBounds.clampWidth(320, PANEL_W);
        int clampedH = ContainerBounds.clampHeight(400, PANEL_H);

        Assertions.assertTrue(clampedW == PANEL_W - ContainerBounds.INNER_INSET * 2
                        && clampedH == PANEL_H - ContainerBounds.INNER_INSET * 2,
                "oversized widget dimensions must fit strictly within the panel interior");
    }

    @Test
    void computesSafeLabelWidthsForLeftCenterAndRightAlignment() {
        int leftAvail = ContainerBounds.maxLabelWidth("left", 112, PANEL_W);
        int centerAvail = ContainerBounds.maxLabelWidth("center", 0, PANEL_W);
        int rightAvail = ContainerBounds.maxLabelWidth("right", 10, PANEL_W);

        Assertions.assertTrue(leftAvail == 58 && centerAvail == 164 && rightAvail == 160,
                "label width budgets must keep left/center/right text inside [6..170]");
    }

    @Test
    void resolvesAnchoredBarRectangleWithClampedSize() {
        MachineBarSpec bar = new MachineBarSpec("energy", 150, 10, 48, 20, "energy", 0);
        ContainerBounds.BarRect rect = ContainerBounds.resolveBar(bar, PANEL_W, PANEL_H, 20, 30);

        Assertions.assertAll("bar rendering and tooltips must share one anchored rectangle",
                () -> Assertions.assertEquals(20 + PANEL_W - ContainerBounds.INNER_INSET - 48, rect.x(),
                        "bar x must be clamped inside the panel's right inset"),
                () -> Assertions.assertEquals(30 + 10, rect.y(), "bar y must include the screen origin"),
                () -> Assertions.assertEquals(48, rect.width(), "bar width must remain unchanged when it fits"),
                () -> Assertions.assertEquals(20, rect.height(), "bar height must remain unchanged when it fits"));
    }
}

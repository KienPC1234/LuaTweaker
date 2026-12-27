package com.luatweaker.common.client;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Pure color conversion and style-variable lookup helpers for the Dear ImGui bridge.
 * Kept headless-testable (no native calls).
 */
final class ImGuiDrawHelper {

    private static final String STYLE_VAR_FLOAT_VALID =
            "Alpha,DisabledAlpha,WindowRounding,WindowBorderSize,ChildRounding,ChildBorderSize,"
                    + "PopupRounding,PopupBorderSize,FrameRounding,FrameBorderSize,IndentSpacing,"
                    + "ScrollbarSize,ScrollbarRounding,GrabMinSize,GrabRounding,TabRounding";

    private static final String STYLE_VAR_VEC2_VALID =
            "WindowPadding,WindowMinSize,WindowTitleAlign,FramePadding,ItemSpacing,"
                    + "ItemInnerSpacing,CellPadding,ButtonTextAlign,SelectableTextAlign";

    private static final Map<String, Integer> STYLE_VAR_FLOATS = ImGuiFlagTables.styleVarFloats();
    private static final Map<String, Integer> STYLE_VAR_VEC2S = ImGuiFlagTables.styleVarVec2s();
    /** Vanilla slot item area is 16x16 GUI pixels; fixed protocol geometry, not tunable. */
    private static final int SLOT_PIXELS = 16;

    private ImGuiDrawHelper() {
    }

    /**
     * Converts LuaTweaker's ARGB packed color ({@code 0xAARRGGBB}) to Dear ImGui's
     * {@code ImDrawList} packed ABGR layout ({@code 0xAABBGGRR}).
     */
    static int argbToImGuiAbgr(int argb) {
        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;
        return (alpha << 24) | (blue << 16) | (green << 8) | red;
    }

    /**
     * Converts Minecraft GUI-scaled container bounds into Dear ImGui window/framebuffer coordinates.
     *
     * @return immutable map with keys {@code x}, {@code y}, {@code width}, {@code height}, and {@code screenClass}
     */
    static Map<String, Object> scaleContainerBounds(int leftPos, int topPos,
                                                    int imageWidth, int imageHeight,
                                                    double guiScale, @NotNull String screenClass) {
        return scaleContainerBounds(leftPos, topPos, imageWidth, imageHeight, guiScale, screenClass, "");
    }

    static Map<String, Object> scaleContainerBounds(int leftPos, int topPos,
                                                    int imageWidth, int imageHeight,
                                                    double guiScale, @NotNull String screenClass,
                                                    @NotNull String title) {
        double safeScale = guiScale > 0.0 && Double.isFinite(guiScale) ? guiScale : 1.0;
        return Map.of(
                "x", leftPos * safeScale,
                "y", topPos * safeScale,
                "width", imageWidth * safeScale,
                "height", imageHeight * safeScale,
                "screenClass", screenClass,
                "title", title
        );
    }

    /**
     * Converts one vanilla menu slot's 16x16 item cell into ImGui display coordinates.
     * Kept pure so headless tests pin the GUI-scale conversion without natives.
     */
    static Map<String, Object> scaleSlotBounds(int containerLeft, int containerTop,
                                               int slotX, int slotY, double guiScale,
                                               int oneBasedIndex) {
        double safeScale = safeScale(guiScale);
        double size = SLOT_PIXELS * safeScale;
        return Map.of(
                "index", oneBasedIndex,
                "x", (containerLeft + slotX) * safeScale,
                "y", (containerTop + slotY) * safeScale,
                "width", size,
                "height", size
        );
    }

    /** True when an ImGui-space point lies inside the given vanilla menu slot cell. */
    static boolean slotContainsPoint(double pointX, double pointY,
                                     int containerLeft, int containerTop,
                                     int slotX, int slotY, double guiScale) {
        double safeScale = safeScale(guiScale);
        double left = (containerLeft + slotX) * safeScale;
        double top = (containerTop + slotY) * safeScale;
        double size = SLOT_PIXELS * safeScale;
        return pointX >= left && pointX <= left + size
                && pointY >= top && pointY <= top + size;
    }

    private static double safeScale(double guiScale) {
        return guiScale > 0.0 && Double.isFinite(guiScale) ? guiScale : 1.0;
    }

    static int parseStyleVarFloat(@Nullable String name) {
        return lookupStyleVar(name, STYLE_VAR_FLOATS, "ImGui:PushStyleVar", STYLE_VAR_FLOAT_VALID);
    }

    static int parseStyleVarVec2(@Nullable String name) {
        return lookupStyleVar(name, STYLE_VAR_VEC2S, "ImGui:PushStyleVarVec2", STYLE_VAR_VEC2_VALID);
    }

    private static int lookupStyleVar(@Nullable String name,
                                      @NotNull Map<String, Integer> lookup,
                                      @NotNull String callName,
                                      @NotNull String validList) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(callName + " needs a style var name. Valid: " + validList + ".");
        }
        Integer constant = lookup.get(name.strip());
        if (constant == null) {
            throw new IllegalArgumentException(
                    callName + " unknown style var '" + name + "'. Valid: " + validList + ".");
        }
        return constant;
    }
}

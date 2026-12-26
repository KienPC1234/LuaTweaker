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

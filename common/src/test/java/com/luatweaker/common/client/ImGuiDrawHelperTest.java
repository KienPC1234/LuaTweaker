package com.luatweaker.common.client;

import imgui.flag.ImGuiStyleVar;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImGuiDrawHelperTest {

    private static final String STYLE_ALPHA = "Alpha";
    private static final String STYLE_WINDOW_PADDING = "WindowPadding";

    @Test
    void argbToImGuiAbgrSwapsRedToBlue() {
        assertEquals(0xFF0000FF, ImGuiDrawHelper.argbToImGuiAbgr(0xFFFF0000),
                "Opaque red ARGB must become opaque red ABGR");
    }

    @Test
    void argbToImGuiAbgrSwapsBlueToRed() {
        assertEquals(0xFFFF0000, ImGuiDrawHelper.argbToImGuiAbgr(0xFF0000FF),
                "Opaque blue ARGB must become opaque blue ABGR");
    }

    @Test
    void argbToImGuiAbgrPreservesAlphaAndGreenInMixedColor() {
        assertEquals(0x80332211, ImGuiDrawHelper.argbToImGuiAbgr(0x80112233),
                "Mixed channels must preserve alpha and green while swapping red and blue");
    }

    @Test
    void parseStyleVarFloatResolvesKnownName() {
        assertEquals(ImGuiStyleVar.Alpha, ImGuiDrawHelper.parseStyleVarFloat(STYLE_ALPHA),
                "Alpha must map to ImGuiStyleVar.Alpha");
    }

    @Test
    void parseStyleVarFloatTrimsWhitespace() {
        assertEquals(ImGuiStyleVar.WindowRounding, ImGuiDrawHelper.parseStyleVarFloat(" WindowRounding "),
                "Whitespace around style var names must be trimmed");
    }

    @Test
    void parseStyleVarFloatRejectsBlankInputWithValidList() {
        assertTrue(captureMessage(() -> ImGuiDrawHelper.parseStyleVarFloat("  ")).contains(STYLE_ALPHA),
                "Error message for blank float style var must include valid names");
    }

    @Test
    void parseStyleVarFloatRejectsVec2OnlyVar() {
        assertThrows(IllegalArgumentException.class,
                () -> ImGuiDrawHelper.parseStyleVarFloat(STYLE_WINDOW_PADDING),
                "Vec2 style var must be rejected by float parser");
    }

    @Test
    void parseStyleVarVec2ResolvesKnownName() {
        assertEquals(ImGuiStyleVar.WindowPadding, ImGuiDrawHelper.parseStyleVarVec2(STYLE_WINDOW_PADDING),
                "WindowPadding must map to ImGuiStyleVar.WindowPadding");
    }

    @Test
    void parseStyleVarVec2RejectsFloatOnlyVar() {
        assertTrue(captureMessage(() -> ImGuiDrawHelper.parseStyleVarVec2(STYLE_ALPHA)).contains(STYLE_ALPHA),
                "Error message for rejected vec2 style var must name the invalid input");
    }

    private static String captureMessage(Runnable call) {
        try {
            call.run();
            throw new AssertionError("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            return e.getMessage() == null ? "" : e.getMessage();
        }
    }
}

package com.luatweaker.text;

import com.luatweaker.api.text.TextSpec;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Edge-case and validation tests for {@link TextServiceImpl}.
 */
class TextEdgeCaseTest {

    private final TextServiceImpl service = new TextServiceImpl();
    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
    }

    @Test
    void rejectsBlankTranslationKey() {
        assertThrows(IllegalArgumentException.class, () -> service.translatable("", null),
                "blank translation key must be rejected");
    }

    @Test
    void rejectsBlankKeybindName() {
        assertThrows(IllegalArgumentException.class, () -> service.keybind("   "),
                "blank keybind name must be rejected");
    }

    @Test
    void rejectsBlankScoreObjective() {
        assertThrows(IllegalArgumentException.class, () -> service.score("player", ""),
                "blank score objective must be rejected");
    }

    @Test
    void concatWithEmptyTableReturnsEmptyJoinNode() {
        TextSpec joined = service.concat(", ", engine.createTable());
        assertEquals("§r", service.toLegacy(joined),
                "concatenating zero parts serializes as a legacy reset code");
    }

    @Test
    void styleRejectsNullNode() {
        assertThrows(IllegalArgumentException.class, () -> service.style(null, engine.createTable()),
                "style must reject a null TextSpec node");
    }

    @Test
    void clickRejectsBlankAction() {
        TextSpec valid = service.literal("ok");
        assertThrows(IllegalArgumentException.class, () -> service.click(valid, "", "cmd"),
                "click must reject a blank action");
    }

    @Test
    void hoverRejectsNullTooltip() {
        TextSpec valid = service.literal("ok");
        assertThrows(IllegalArgumentException.class, () -> service.hover(valid, null),
                "hover must reject a null tooltip");
    }
}

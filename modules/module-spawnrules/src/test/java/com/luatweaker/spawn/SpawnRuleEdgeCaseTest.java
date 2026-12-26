package com.luatweaker.spawn;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Edge-case and state-transition tests for {@link SpawnRuleServiceImpl}.
 */
class SpawnRuleEdgeCaseTest {

    private static final String OVERWORLD = "minecraft:overworld";

    private ILuaEngine engine;
    private SpawnRuleServiceImpl service;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        service = new SpawnRuleServiceImpl(engine);
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
    }

    @Test
    void clearHandlerRejectsBlankDimensionId() {
        assertThrows(IllegalArgumentException.class, () -> service.clearHandler(""),
                "clearHandler must reject a blank dimension id");
    }

    @Test
    void clearRulesRejectsBlankDimensionId() {
        assertThrows(IllegalArgumentException.class, () -> service.clearRules("   "),
                "clearRules must reject a blank dimension id");
    }

    @Test
    void registerHandlerRejectsNonFunctionValue() {
        assertThrows(IllegalArgumentException.class, () -> service.registerHandler(OVERWORLD, "not-a-fn"),
                "registerHandler must reject non-function values");
    }

    @Test
    void clearHandlerRemovesOnlyTargetDimension() {
        engine.executeStringOrThrow("_h = function() end", "test");
        var handler = engine.getGlobalEnvironment().rawget("_h");
        service.registerHandler(OVERWORLD, handler);
        service.clearHandler(OVERWORLD);
        assertNull(service.getHandler(OVERWORLD),
                "clearHandler must remove the registered handler for that dimension");
    }

    @Test
    void clearAllResetsHandlersAndAdvancesRulesVersion() {
        long before = service.getRulesVersion();
        engine.executeStringOrThrow("_h = function() end", "test");
        var handler = engine.getGlobalEnvironment().rawget("_h");
        service.registerHandler(OVERWORLD, handler);
        service.clearAll();
        assertTrue(service.getRegisteredDimensions().isEmpty() && service.getRulesVersion() > before,
                "clearAll must remove all handlers and bump rulesVersion");
    }
}

package com.luatweaker.events;

import com.luatweaker.api.event.EventNames;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.core.logger.AsyncFileLogger;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Pins the Lua-facing {@code Events.Names} table against the Java {@link EventNames} constants. */
class EventNamesTableTest {

    private ILuaEngine engine;
    private ILuaTable names;

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @BeforeEach
    void setUp() {
        EventServiceImpl.fireTeardownHooks();
        engine = LuaEngineFactory.create(false);
        EventLuaBinding.registerBindings(engine);
        names = engine.getGlobalEnvironment().rawget("Events").asTable().rawget("Names").asTable();
    }

    @AfterEach
    void tearDown() {
        EventServiceImpl.fireTeardownHooks();
    }

    @Test
    void namesTableMirrorsEveryJavaEventNameConstant() {
        Assertions.assertAll("Events.Names must expose every EventNames constant",
                () -> Assertions.assertEquals(EventNames.ON_SCRIPT_UNLOAD,
                        names.rawget("OnScriptUnload").asString(),
                        "OnScriptUnload must match EventNames.ON_SCRIPT_UNLOAD"),
                () -> Assertions.assertEquals(EventNames.CONTAINER_OPENED,
                        names.rawget("ContainerOpened").asString(),
                        "ContainerOpened must match EventNames.CONTAINER_OPENED"),
                () -> Assertions.assertEquals(EventNames.CONTAINER_ITEM_REJECTED,
                        names.rawget("ContainerItemRejected").asString(),
                        "ContainerItemRejected must match EventNames.CONTAINER_ITEM_REJECTED"));
    }

    @Test
    void namesConstantsCanBeUsedForListen() {
        engine.executeStringOrThrow("""
                _unloadRan = false
                Events:Listen(Events.Names.OnScriptUnload, function()
                    _unloadRan = true
                end)
                """, "events_names_listen");

        EventServiceImpl.fireTeardownHooks();

        Assertions.assertTrue(
                engine.getGlobalEnvironment().rawget("_unloadRan").asBoolean(),
                "a listener registered with Events.Names.OnScriptUnload must run on teardown");
    }
}

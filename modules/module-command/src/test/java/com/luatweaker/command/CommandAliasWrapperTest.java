package com.luatweaker.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies alias wrappers resolve their path live and stop working after unregister. */
class CommandAliasWrapperTest {

    private static final String MOD = "test_mod";
    private static final String NAME = "hello";
    private static final String ALIAS = "hi";
    private static final String RUNNING_DEF =
        "{ Aliases = { 'hi' }, Handler = function() _G._ran = true end }";

    @BeforeEach
    void setUp() {
        CommandServiceImpl.clear();
    }

    @AfterAll
    static void tearDown() {
        AsyncFileLogger.get().shutdown();
    }

    @Test
    void aliasWrapperStaysRegisteredThroughAliasPath() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(MOD);
        CommandTestFixture.register(engine, NAME, RUNNING_DEF);

        assertTrue(new LuaCommandWrapper(ALIAS).isRegistered(),
            "an alias wrapper must resolve the definition stored under the alias path");
    }

    @Test
    void aliasWrapperExecutesThroughAliasPath() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(MOD);
        CommandTestFixture.register(engine, NAME, RUNNING_DEF);

        assertEquals(1, new LuaCommandWrapper(ALIAS).execute(new MockCommandSender(true, 4)),
            "executing through an alias must reach the shared handler");
    }

    @Test
    void aliasWrapperRunsHandler() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(MOD);
        CommandTestFixture.register(engine, NAME, RUNNING_DEF);
        new LuaCommandWrapper(ALIAS).execute(new MockCommandSender(true, 4));

        assertTrue(CommandWrapperFixture.handlerRan(engine),
            "the handler behind the alias must run");
    }

    @Test
    void removedAliasWrapperIsNoLongerRegistered() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(MOD);
        CommandTestFixture.register(engine, NAME, RUNNING_DEF);
        CommandTestFixture.unregister(engine, NAME);

        assertFalse(new LuaCommandWrapper(ALIAS).isRegistered(),
            "after removal the stale alias wrapper must report unregistered so tab-complete hides it");
    }
}

package com.luatweaker.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Same-engine multi-mod ownership and runtime-call rejection (no global mod spoofing). */
class CommandOwnershipSecurityTest {

    private static final String COMMAND = "summon";
    private static final String V1_DEF = "{ Description = 'v1', Handler = function() end }";
    private static final String V2_DEF = "{ Description = 'v2', Handler = function() end }";

    @BeforeEach
    void setUp() {
        CommandServiceImpl.clear();
    }

    @AfterAll
    static void tearDown() {
        AsyncFileLogger.get().shutdown();
    }

    private static ILuaEngine engineWithModACommand() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(CommandTestFixture.MOD_A);
        CommandTestFixture.register(engine, COMMAND, V1_DEF);
        return engine;
    }

    @Test
    void sameEngineForeignModCannotTakeOverCommand() {
        ILuaEngine engine = engineWithModACommand();
        CommandTestFixture.setModIdentity(engine, CommandTestFixture.MOD_B);

        Assertions.assertFalse(CommandTestFixture.register(engine, COMMAND, V2_DEF),
            "a second mod on the same engine must not replace the first mod's command");
    }

    @Test
    void sameEngineForeignModKeepsOriginalOwner() {
        ILuaEngine engine = engineWithModACommand();
        CommandTestFixture.setModIdentity(engine, CommandTestFixture.MOD_B);
        CommandTestFixture.register(engine, COMMAND, V2_DEF);

        Assertions.assertEquals(CommandTestFixture.MOD_A, CommandServiceImpl.get(COMMAND).modId(),
            "the original owner must keep the command after a rejected same-engine takeover");
    }

    @Test
    void runtimeRegisterWithoutLoadingContextIsRejected() {
        ILuaEngine engine = engineWithModACommand();

        Assertions.assertFalse(CommandTestFixture.registerWithoutLoadingContext(engine, COMMAND, V2_DEF),
            "a runtime call outside mod loading must not overwrite a live command");
    }

    @Test
    void runtimeRegisterLeavesLiveDefinitionUntouched() {
        ILuaEngine engine = engineWithModACommand();
        CommandTestFixture.registerWithoutLoadingContext(engine, COMMAND, V2_DEF);

        Assertions.assertEquals("v1", CommandServiceImpl.get(COMMAND).description(),
            "a rejected runtime registration must leave the live definition untouched");
    }

    @Test
    void runtimeUnregisterWithoutLoadingContextIsRejected() {
        ILuaEngine engine = engineWithModACommand();

        Assertions.assertFalse(CommandTestFixture.unregisterWithoutLoadingContext(engine, COMMAND),
            "a runtime call outside mod loading must not unregister a live command");
    }

    @Test
    void runtimeUnregisterKeepsOriginalOwner() {
        ILuaEngine engine = engineWithModACommand();
        CommandTestFixture.unregisterWithoutLoadingContext(engine, COMMAND);

        Assertions.assertEquals(CommandTestFixture.MOD_A, CommandServiceImpl.get(COMMAND).modId(),
            "a rejected runtime unregister must leave the owner in place");
    }
}

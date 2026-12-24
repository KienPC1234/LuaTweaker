package com.luatweaker.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Rejected-path bookkeeping keeps help/doctor/wrappers aligned with the Brigadier tree. */
class CommandRejectionStatusTest {

    private static final String MOD = "test_mod";
    private static final String NAME = "hello";
    private static final String ALIAS = "hi";
    private static final String REASON = "occupied by vanilla";
    private static final String ALIASED_DEF = "{ Aliases = { 'hi' }, Handler = function() end }";

    @BeforeEach
    void setUp() {
        CommandServiceImpl.clear();
    }

    @AfterAll
    static void tearDown() {
        AsyncFileLogger.get().shutdown();
    }

    private CommandDefinition registerAliased() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(MOD);
        CommandTestFixture.register(engine, NAME, ALIASED_DEF);
        return CommandServiceImpl.get(NAME);
    }

    @Test
    void rejectedPrimaryIsNotLive() {
        registerAliased();
        CommandRejectionRegistry.mark(NAME, REASON);

        Assertions.assertNull(CommandServiceImpl.getLive(NAME),
            "getLive must hide a rejected path from wrappers");
    }

    @Test
    void rejectedPathExposesReasonInSnapshot() {
        registerAliased();
        CommandRejectionRegistry.mark(NAME, REASON);

        Assertions.assertEquals(REASON, CommandRejectionRegistry.snapshot().get(NAME),
            "the rejection snapshot must expose the recorded reason");
    }

    @Test
    void definitionWithOnlyRejectedPathIsNotLive() {
        ILuaEngine engine = CommandTestFixture.engineWithMod(MOD);
        CommandTestFixture.register(engine, NAME, CommandTestFixture.MINIMAL_DEF);
        CommandDefinition def = CommandServiceImpl.get(NAME);
        CommandRejectionRegistry.mark(NAME, REASON);

        Assertions.assertFalse(CommandRejectionRegistry.isDefinitionLive(def),
            "a definition whose only path is rejected must not count as live");
    }

    @Test
    void rejectedPrimaryWithLiveAliasStaysLiveThroughAlias() {
        CommandDefinition def = registerAliased();
        CommandRejectionRegistry.mark(NAME, REASON);

        Assertions.assertEquals(List.of(ALIAS), CommandRejectionRegistry.livePaths(def),
            "livePaths must list only the still-live alias path");
    }

    @Test
    void rejectedPathsOfListsRejectedPrimary() {
        CommandDefinition def = registerAliased();
        CommandRejectionRegistry.mark(NAME, REASON);

        Assertions.assertEquals(List.of(NAME), CommandRejectionRegistry.rejectedPathsOf(def),
            "rejectedPathsOf must report the rejected primary path");
    }

    @Test
    void clearingRejectionRestoresLivePath() {
        registerAliased();
        CommandRejectionRegistry.mark(NAME, REASON);
        CommandRejectionRegistry.clearPath(NAME);

        Assertions.assertNotNull(CommandServiceImpl.getLive(NAME),
            "clearing a rejection must restore the live lookup for the path");
    }
}

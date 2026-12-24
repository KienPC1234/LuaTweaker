package com.luatweaker.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Prefix-conflict and reserved-root rules for command paths. */
class CommandPathConflictTest {

    private static final String MOD = "test_mod";
    private static final String SHOP = "shop";
    private static final String SHOP_BUY = "shop/buy";
    private static final String SHOP_LIST = "shop/list";
    private static final String SHOP_RELOAD = "shop/reload";

    @BeforeEach
    void setUp() {
        CommandServiceImpl.clear();
    }

    @AfterAll
    static void tearDown() {
        AsyncFileLogger.get().shutdown();
    }

    private static ILuaEngine freshEngine() {
        return CommandTestFixture.engineWithMod(MOD);
    }

    @Test
    void rejectsChildUnderLeafCommand() {
        ILuaEngine engine = freshEngine();
        List<Boolean> results = List.of(
            CommandTestFixture.register(engine, SHOP, CommandTestFixture.MINIMAL_DEF),
            CommandTestFixture.register(engine, SHOP_BUY, CommandTestFixture.MINIMAL_DEF));

        Assertions.assertEquals(List.of(true, false), results,
            "a command path must not be registered as a child of another command's leaf path");
    }

    @Test
    void rejectsLeafOnExistingNamespace() {
        ILuaEngine engine = freshEngine();
        List<Boolean> results = List.of(
            CommandTestFixture.register(engine, SHOP_BUY, CommandTestFixture.MINIMAL_DEF),
            CommandTestFixture.register(engine, SHOP, CommandTestFixture.MINIMAL_DEF));

        Assertions.assertEquals(List.of(true, false), results,
            "a leaf command must not be registered on a namespace already used by another command");
    }

    @Test
    void rejectsReservedTopLevelRootsWithChildren() {
        ILuaEngine engine = freshEngine();
        List<Boolean> results = List.of(
            CommandTestFixture.register(engine, "dimension/foo", CommandTestFixture.MINIMAL_DEF),
            CommandTestFixture.register(engine, "gui/bar", CommandTestFixture.MINIMAL_DEF),
            CommandTestFixture.register(engine, "doctor/baz", CommandTestFixture.MINIMAL_DEF));

        Assertions.assertEquals(List.of(false, false, false), results,
            "a reserved top-level name must stay blocked even when used as a namespace prefix");
    }

    @Test
    void allowsSiblingNestedPaths() {
        ILuaEngine engine = freshEngine();
        List<Boolean> results = List.of(
            CommandTestFixture.register(engine, SHOP_BUY, CommandTestFixture.MINIMAL_DEF),
            CommandTestFixture.register(engine, SHOP_LIST, CommandTestFixture.MINIMAL_DEF));

        Assertions.assertEquals(List.of(true, true), results,
            "sibling commands under a shared namespace root must coexist");
    }

    @Test
    void allowsReservedWordAsNestedSegment() {
        ILuaEngine engine = freshEngine();

        Assertions.assertTrue(CommandTestFixture.register(engine, SHOP_RELOAD, CommandTestFixture.MINIMAL_DEF),
            "reserved words must only be blocked as the top-level segment");
    }
}

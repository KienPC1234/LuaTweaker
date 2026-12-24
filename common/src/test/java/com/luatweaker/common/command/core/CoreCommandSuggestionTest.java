package com.luatweaker.common.command.core;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.core.vm.LuaEngineFactory;
import com.luatweaker.dimension.DimensionServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Verifies built-in /lt commands expose contextual tab-completion candidates. */
class CoreCommandSuggestionTest {

    private static final String DIMENSION = "luatweaker:suggest_test";

    private ILuaEngine engine;
    private Object previousService;

    @BeforeEach
    void setUp() {
        previousService = LuaServiceRegistry.get("DimensionServiceImpl");
        engine = LuaEngineFactory.create(false);
        DimensionServiceImpl service = new DimensionServiceImpl(engine);
        service.create(DIMENSION, engine.createTable());
        LuaServiceRegistry.register("DimensionServiceImpl", service);
    }

    @AfterEach
    void tearDown() {
        if (previousService != null) {
            LuaServiceRegistry.register("DimensionServiceImpl", previousService);
        }
        engine.shutdown();
    }

    @Test
    void simpleCoreCommandsSuggestTheirModes() {
        MockCommandSender sender = new MockCommandSender();

        Assertions.assertAll("simple /lt command suggestions",
                () -> Assertions.assertEquals(CoreCommandSuggestions.RELOAD_MODES,
                        new ReloadCommand().suggest(sender, ""),
                        "/lt reload must suggest its three modes"),
                () -> Assertions.assertEquals(List.of(),
                        new ReloadCommand().suggest(sender, "data "),
                        "/lt reload takes no further arguments"),
                () -> Assertions.assertEquals(CoreCommandSuggestions.DEBUG_MODES,
                        new DebugCommand().suggest(sender, ""),
                        "/lt debug must suggest on and off"),
                () -> Assertions.assertEquals(List.of("jei"),
                        new GuiCommand().suggest(sender, ""),
                        "/lt gui must suggest the jei mode"));
    }

    @Test
    void dimensionAndTeleportSuggestSubcommandsAndIds() {
        MockCommandSender sender = new MockCommandSender();

        Assertions.assertAll("dimension suggestions",
                () -> Assertions.assertEquals(List.of("list", "info", "tp", "bench"),
                        new DimensionCommand().suggest(sender, ""),
                        "/lt dimension must suggest its sub-commands"),
                () -> Assertions.assertEquals(List.of(DIMENSION),
                        new DimensionCommand().suggest(sender, "info "),
                        "info must suggest registered dimension ids"),
                () -> Assertions.assertEquals(List.of(DIMENSION),
                        new TeleportCommand().suggest(sender, ""),
                        "/lt tp must suggest registered dimension ids"),
                () -> Assertions.assertEquals(List.of(),
                        new DimensionCommand().suggest(sender, "list "),
                        "list accepts no second argument"));
    }

    @Test
    void spawnCommandSuggestsSubcommandsAndDimensionIds() {
        MockCommandSender sender = new MockCommandSender();

        Assertions.assertAll("spawn suggestions",
                () -> Assertions.assertEquals(List.of("list", "clear", "test", "spawn"),
                        new SpawnCommand().suggest(sender, ""),
                        "/lt spawn must suggest its sub-commands"),
                () -> Assertions.assertEquals(List.of(DIMENSION),
                        new SpawnCommand().suggest(sender, "list "),
                        "spawn list must suggest registered dimension ids"),
                () -> Assertions.assertEquals(List.of(),
                        new SpawnCommand().suggest(sender, "spawn 1 2"),
                        "spawn count needs no further suggestions"));
    }

    @Test
    void spawnSpawnSuggestsEntityIds() {
        MockCommandSender sender = new MockCommandSender();
        List<String> ids = new SpawnCommand().suggest(sender, "spawn ");

        Assertions.assertTrue(ids.contains("minecraft:zombie"),
                "spawn must suggest vanilla entity ids, got: " + ids);
    }
}

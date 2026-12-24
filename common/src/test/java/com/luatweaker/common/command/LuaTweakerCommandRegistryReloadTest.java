package com.luatweaker.common.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.command.CommandLuaBinding;
import com.luatweaker.command.CommandRejectionRegistry;
import com.luatweaker.command.CommandServiceImpl;
import com.luatweaker.core.mod.LuaModContext;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.core.vm.LuaEngineFactory;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression coverage for dispatcher replacement on reload: Minecraft creates a
 * fresh CommandDispatcher on every resource reload, so Lua commands must be
 * registered again on the new dispatcher, and collisions rejected there must be
 * marked so help/doctor do not present them as live.
 */
class LuaTweakerCommandRegistryReloadTest {

    private static final String MOD_ID = "reload_test_mod";
    private static final String LUA_COMMAND = "hello";
    private static final File LUA_ROOT = new File("build/test-lua");

    private Object previousService;

    @BeforeEach
    void setUp() {
        previousService = LuaServiceRegistry.get("CommandServiceImpl");
        CommandServiceImpl.clear();
        ILuaEngine engine = LuaEngineFactory.create(false);
        CommandLuaBinding.registerBindings(engine);
        LuaModContext.pushLoadingMod(MOD_ID);
        try {
            engine.executeString(
                "Commands:Register('" + LUA_COMMAND + "', { Handler = function() end })",
                "register_lua_command");
        } finally {
            LuaModContext.popLoadingMod();
        }
    }

    @AfterEach
    void tearDown() {
        CommandServiceImpl.clear();
        if (previousService != null) {
            LuaServiceRegistry.register("CommandServiceImpl", previousService);
        }
    }

    @Test
    void firstDispatcherReceivesLuaCommand() {
        LuaTweakerCommandRegistry registry = new LuaTweakerCommandRegistry(LUA_ROOT);
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

        registry.build(dispatcher);

        assertNotNull(dispatcher.getRoot().getChild(LUA_COMMAND),
            "the first dispatcher must contain the live Lua command");
    }

    @Test
    void freshDispatcherReceivesExistingLuaCommands() {
        LuaTweakerCommandRegistry registry = new LuaTweakerCommandRegistry(LUA_ROOT);
        registry.build(new CommandDispatcher<>());
        CommandDispatcher<CommandSourceStack> second = new CommandDispatcher<>();

        registry.build(second);

        assertNotNull(second.getRoot().getChild(LUA_COMMAND),
            "a fresh dispatcher built after reload must register the Lua command again");
    }

    @Test
    void occupiedPathIsMarkedRejected() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.register(Commands.literal(LUA_COMMAND));
        LuaTweakerCommandRegistry registry = new LuaTweakerCommandRegistry(LUA_ROOT);

        registry.build(dispatcher);

        assertTrue(CommandRejectionRegistry.snapshot().containsKey(LUA_COMMAND),
            "a path refused by the Brigadier tree must be recorded as rejected");
    }

    @Test
    void rejectedDefinitionIsNotLive() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.register(Commands.literal(LUA_COMMAND));
        LuaTweakerCommandRegistry registry = new LuaTweakerCommandRegistry(LUA_ROOT);
        registry.build(dispatcher);

        assertFalse(CommandRejectionRegistry.isDefinitionLive(CommandServiceImpl.get(LUA_COMMAND)),
            "a definition whose only path was rejected must not count as live");
    }
}

package com.luatweaker.common.command.core;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.command.CommandLuaBinding;
import com.luatweaker.command.CommandRejectionRegistry;
import com.luatweaker.command.CommandServiceImpl;
import com.luatweaker.core.mod.LuaModContext;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Help hides commands rejected by the Brigadier tree; doctor reports them as rejected. */
class CommandRejectedDisplayTest {

    private static final String MOD_ID = "display_test_mod";
    private static final String LUA_COMMAND = "hidden_cmd";
    private static final String REJECT_REASON = "occupied by another command";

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
                "register_display_command");
        } finally {
            LuaModContext.popLoadingMod();
        }
        CommandRejectionRegistry.mark(LUA_COMMAND, REJECT_REASON);
    }

    @AfterEach
    void tearDown() {
        CommandServiceImpl.clear();
        if (previousService != null) {
            LuaServiceRegistry.register("CommandServiceImpl", previousService);
        }
    }

    @Test
    void helpHidesRejectedLuaCommand() {
        MockCommandSender sender = new MockCommandSender();
        new HelpCommand(List.of()).execute(sender, new String[0]);

        assertFalse(sender.messages.stream().anyMatch(line -> line.contains(LUA_COMMAND)),
            "help must not advertise a Lua command rejected by the dispatcher, got: " + sender.messages);
    }

    @Test
    void doctorMarksRejectedLuaCommand() {
        MockCommandSender sender = new MockCommandSender();
        new DoctorCommand().execute(sender, new String[0]);

        assertTrue(sender.messages.stream().anyMatch(line -> line.contains(LUA_COMMAND)
                        && line.contains("rejected")),
            "doctor must show a rejected Lua command as rejected, got: " + sender.messages);
    }
}

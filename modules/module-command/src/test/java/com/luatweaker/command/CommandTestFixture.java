package com.luatweaker.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.core.mod.LuaModContext;
import com.luatweaker.core.vm.LuaEngineFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Creates a Lua engine with the Commands service bound and an optional mod
 * identity installed, plus the definition snippets shared by the command tests.
 */
final class CommandTestFixture {

    static final String MOD_ID = "test_mod";
    static final String MOD_A = "mod_a";
    static final String MOD_B = "mod_b";

    static final String MINIMAL_DEF = "{ Handler = function() end }";

    static final String VALID_DEF = "{ Description = 'A test command', PermissionLevel = 1, "
        + "ConsoleAllowed = false, Usage = '/lt ping <x>', Handler = function(sender, args) end }";

    static final String PERMISSION_ONE_DEF = "{ PermissionLevel = 1, Handler = function() end }";

    static final String HELLO_DEF = """
        { Handler = function(sender, args)
            _G._senderName = sender.Name
            _G._senderIsPlayer = sender.IsPlayer
            _G._senderHeldItem = sender.HeldItemId
            _G._senderHasPerm = sender:HasPermission(2)
            _G._argCount = #args
            _G._arg1 = args[1]
            sender:SendSuccess('Hi ' .. args[1])
            return true
          end }
        """;

    static final String FAIL_DEF = "{ Handler = function(sender, args) return false end }";
    static final String SILENT_DEF = "{ Handler = function(sender, args) end }";
    static final String BOOM_DEF = "{ Handler = function(sender, args) error('kaboom') end }";

    /** The mod identity currently installed on each test engine. */
    private static final Map<ILuaEngine, String> MOD_BY_ENGINE = new ConcurrentHashMap<>();

    private CommandTestFixture() {
    }

    static ILuaEngine engineWithMod(String modId) {
        ILuaEngine engine = LuaEngineFactory.create(false);
        CommandLuaBinding.registerBindings(engine);
        setModIdentity(engine, modId);
        return engine;
    }

    /** Switches the engine's global mod table and loading identity (same-engine multi-mod tests). */
    static void setModIdentity(ILuaEngine engine, String modId) {
        setModGlobal(engine, modId);
        MOD_BY_ENGINE.put(engine, modId);
    }

    static boolean register(ILuaEngine engine, String name, String definition) {
        return withLoadingMod(engine, () -> registerRaw(engine, name, definition));
    }

    static boolean unregister(ILuaEngine engine, String name) {
        return withLoadingMod(engine, () -> unregisterRaw(engine, name));
    }

    /** Runs Commands:Register without a loading context (simulates a runtime callback). */
    static boolean registerWithoutLoadingContext(ILuaEngine engine, String name, String definition) {
        return registerRaw(engine, name, definition);
    }

    /** Runs Commands:Unregister without a loading context (simulates a runtime callback). */
    static boolean unregisterWithoutLoadingContext(ILuaEngine engine, String name) {
        return unregisterRaw(engine, name);
    }

    private static boolean registerRaw(ILuaEngine engine, String name, String definition) {
        engine.executeString(
            "local ok = Commands:Register('" + name + "', " + definition + ")\n"
                + "_G._registerResult = ok and 'true' or 'false'",
            "register_test"
        );
        return "true".equals(engine.getGlobalEnvironment().rawget("_registerResult").asString());
    }

    private static boolean unregisterRaw(ILuaEngine engine, String name) {
        engine.executeString(
            "local ok = Commands:Unregister('" + name + "')\n"
                + "_G._unregisterResult = ok and 'true' or 'false'",
            "unregister_test"
        );
        return "true".equals(engine.getGlobalEnvironment().rawget("_unregisterResult").asString());
    }

    private static boolean withLoadingMod(ILuaEngine engine, BooleanSupplier action) {
        String modId = MOD_BY_ENGINE.get(engine);
        if (modId != null) {
            LuaModContext.pushLoadingMod(modId);
        }
        try {
            return action.getAsBoolean();
        } finally {
            if (modId != null) {
                LuaModContext.popLoadingMod();
            }
        }
    }

    private static void setModGlobal(ILuaEngine engine, String modId) {
        ILuaTable modTable = engine.createTable();
        modTable.rawset("ID", engine.wrapString(modId));
        engine.getGlobalEnvironment().rawset("mod", modTable);
        engine.getGlobalEnvironment().rawset("Mod", modTable);
    }
}

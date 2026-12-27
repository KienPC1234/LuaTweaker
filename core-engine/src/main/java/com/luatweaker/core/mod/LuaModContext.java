package com.luatweaker.core.mod;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaException;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Helper for resolving the owning LuaMod of the currently executing Lua code.
 *
 * <p>The engine's {@code mod} / {@code Mod} global is set by
 * {@link LuaModManager} to the table of the mod whose entrypoint is running.
 * NOTE: this global is only trustworthy while an entrypoint executes; runtime
 * permission decisions must NOT be based on it (see {@link #resolveCurrentModId}).</p>
 */
public final class LuaModContext {
    /**
     * Java-side stack of the mod whose entrypoint/OnEnable is currently executing. Unlike the
     * {@code mod} global this cannot be spoofed by Lua, so permission checks and command ownership
     * use it whenever it is available.
     */
    private static final ThreadLocal<Deque<String>> LOADING_MOD =
            ThreadLocal.withInitial(ArrayDeque::new);

    private LuaModContext() {}

    public static void pushLoadingMod(@NotNull String modId) {
        LOADING_MOD.get().push(modId);
    }

    public static void popLoadingMod() {
        Deque<String> stack = LOADING_MOD.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            LOADING_MOD.remove();
        }
    }

    /** @return the mod whose entrypoint is executing on this thread, or null outside a load. */
    public static @Nullable String currentLoadingMod() {
        Deque<String> stack = LOADING_MOD.get();
        return stack.isEmpty() ? null : stack.peek();
    }

    /**
     * Resolves the id of the Lua mod whose script is currently running from
     * the engine's global {@code mod} / {@code Mod} table.
     *
     * <p>WARNING: this is only trustworthy while a mod's entrypoint
     * ({@code main.lua} / {@code OnEnable}) is executing. After the load cycle
     * the global points at the last loaded mod, and scripts can overwrite the
     * table themselves - so it MUST NOT be used for runtime permission
     * decisions. Permission-gated runtime APIs resolve grants from the
     * Java-side mod registry (see module-update {@code WebServiceImpl}).</p>
     *
     * @return the mod id, or null when no mod context is active.
     */
    public static @Nullable String resolveCurrentModId(@NotNull ILuaEngine engine) {
        try {
            ILuaValue modVal = engine.getGlobalEnvironment().rawget("mod");
            if (modVal == null || modVal.isNil()) {
                modVal = engine.getGlobalEnvironment().rawget("Mod");
            }
            if (modVal != null && !modVal.isNil() && modVal.isTable()) {
                ILuaValue idVal = modVal.asTable().rawget("ID");
                if (idVal != null && !idVal.isNil()) {
                    return idVal.asString();
                }
            }
        } catch (LuaException | IllegalStateException e) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "LuaModContext: failed while resolving owning mod id: " + e.getMessage());
        }
        return null;
    }
}

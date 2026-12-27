package com.luatweaker.common.interaction;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.CommonServerHolder;
import com.luatweaker.core.mod.LuaMod;
import com.luatweaker.core.mod.LuaModManager;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Permission-gated console command execution on the server thread.
 */
final class ConsoleCommandOps {

    private static final String COMMAND_PERMISSION = "commands.execute";

    private ConsoleCommandOps() {
    }

    static boolean executeCommand(@NotNull String command) {
        return executeOn(CommonServerHolder.get(), command);
    }

    private static boolean executeOn(@Nullable MinecraftServer server, @Nullable String command) {
        if (server == null || command == null || command.isBlank()) {
            return false;
        }
        if (!hasCommandPermission()) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "ExecuteCommand rejected: no loaded mod declares the '" + COMMAND_PERMISSION
                            + "' permission in manifest.json. Command: '" + command + "'");
            return false;
        }
        if (!server.isSameThread()) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "ExecuteCommand rejected: must run on the server thread (command: '" + command + "')");
            return false;
        }
        if (server.overworld() == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "executeCommand skipped (world not ready): '" + command + "'");
            return false;
        }
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
        return true;
    }

    private static boolean hasCommandPermission() {
        for (LuaMod mod : LuaModManager.getLoadedMods().values()) {
            if (mod.getManifest().permissions().contains(COMMAND_PERMISSION)) {
                return true;
            }
        }
        return false;
    }
}

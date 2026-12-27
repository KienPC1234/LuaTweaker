package com.luatweaker.common.command.core;

import com.luatweaker.api.command.ICommandSender;
import com.luatweaker.api.command.ILuaTweakerCommand;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.common.command.CommandSuggestionSupport;
import com.luatweaker.common.config.LuaTweakerConfig;
import com.luatweaker.common.util.CallbackFirewall;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;

/**
 * /luatweaker debug [on|off]
 *
 * Toggles the debug flag at runtime without requiring a server restart.
 * When no argument is given, prints the current debug state.
 */
public class DebugCommand implements ILuaTweakerCommand {

    @Override
    public String getName() { return "debug"; }

    @Override
    public String getDescription() { return "Toggle debug mode. Usage: debug [on|off]"; }

    @Override
    public int getPermissionLevel() { return 4; } // server owner only

    @Override
    public @NotNull List<String> suggest(@NotNull ICommandSender sender, @NotNull String typedTail) {
        return CommandSuggestionSupport.completingIndex(typedTail) == 0
                ? CoreCommandSuggestions.DEBUG_MODES : List.of();
    }

    @Override
    public int execute(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            boolean current = isDebug();
            sender.sendMessage("§6[LuaTweaker] Debug mode is currently §e" + (current ? "ON" : "OFF") + "§6.");
            return 1;
        }
        String flag = args[0].toLowerCase(Locale.ROOT);
        if ("on".equals(flag) || "true".equals(flag) || "1".equals(flag)) {
            setDebug(true);
            sender.sendSuccess("§aDebug mode §lENABLED§r§a. Reload scripts to apply.");
        } else if ("off".equals(flag) || "false".equals(flag) || "0".equals(flag)) {
            setDebug(false);
            sender.sendSuccess("§eDebug mode §lDISABLED§r§e. Reload scripts to apply.");
        } else {
            sender.sendError("Unknown argument: " + args[0] + ". Use 'on' or 'off'.");
            return 0;
        }
        return 1;
    }

    private boolean isDebug() {
        return CallbackFirewall.supply(LuaTweakerConfig::isDebug, false,
                LogStage.SYSTEM, () -> "debug flag read");
    }

    private void setDebug(boolean value) {
        CallbackFirewall.run(() -> LuaTweakerConfig.setDebug(value),
                LogStage.SYSTEM, () -> "Ignored exception");
    }
}

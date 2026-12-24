package com.luatweaker.api.command;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * A single LuaTweaker sub-command that can be registered on any platform.
 *
 * <h3>Extension guide</h3>
 * <ol>
 *   <li>Create a new class in {@code common} (or a loader-specific platform module)
 *       that implements {@code ILuaTweakerCommand}.</li>
 *   <li>Register it via {@code LuaTweakerCommandRegistry.register(myCmd)} during
 *       command registration ({@code CommandRegistrationEvent}).</li>
 *   <li>The command will be reachable as
 *       {@code /luatweaker <getName()> [args…]}.</li>
 * </ol>
 */
public interface ILuaTweakerCommand {

    /**
     * The sub-command name (no spaces, lower-case).
     * Used as the Brigadier literal node: {@code /luatweaker <name>}.
     */
    String getName();

    /**
     * Short one-line description shown in {@code /luatweaker help}.
     */
    String getDescription();

    /**
     * Required operator permission level (0 = all, 2 = op, 4 = server owner).
     * Default: 2 (operator).
     */
    default int getPermissionLevel() { return 2; }

    /**
     * Whether this command can be run from the server console.
     * Default: true.
     */
    default boolean isConsoleAllowed() { return true; }

    /**
     * Execute the command.
     *
     * @param sender  The command sender (player or console).
     * @param args    Remaining arguments after the sub-command literal.
     * @return        Brigadier result code (1 = success, 0 = failure).
     */
    int execute(ICommandSender sender, String... args);

    /**
     * Execute the command with the raw argument tail as typed by the user.
     * The default implementation tokenizes on whitespace and delegates to
     * {@link #execute}; Lua commands override this to preserve the raw text
     * (exposed to Lua handlers as the third {@code raw} argument).
     *
     * @param sender  The command sender (player or console).
     * @param raw     The full argument tail exactly as typed (may be blank).
     * @return        Brigadier result code (1 = success, 0 = failure).
     */
    default int executeRaw(ICommandSender sender, String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        String[] args = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
        return execute(sender, args);
    }

    /**
     * Tab-completion candidates for the argument currently being typed.
     *
     * @param sender the command sender requesting completion
     * @param typedTail full argument tail typed so far (may be blank)
     * @return candidate tokens for the current token, or an empty list for none
     */
    default @NotNull List<String> suggest(@NotNull ICommandSender sender, @NotNull String typedTail) {
        return List.of();
    }
}

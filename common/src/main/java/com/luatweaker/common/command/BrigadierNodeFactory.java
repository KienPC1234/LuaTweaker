package com.luatweaker.common.command;

import com.luatweaker.api.command.ILuaTweakerCommand;
import com.luatweaker.command.LuaCommandWrapper;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.jetbrains.annotations.NotNull;
import org.luava.runtime.LuaException;

import java.util.Arrays;
import java.util.Set;

/**
 * Builds the Brigadier nodes for one {@link ILuaTweakerCommand}.
 *
 * <p>Kept separate from {@link LuaTweakerCommandRegistry} so the registry only owns
 * registration bookkeeping while the Brigadier DSL wiring lives here.</p>
 */
final class BrigadierNodeFactory {

    private BrigadierNodeFactory() {
    }

    /** Builds a top-level literal (plus its two execution variants) for a built-in command. */
    static @NotNull LiteralArgumentBuilder<CommandSourceStack> subCommand(@NotNull ILuaTweakerCommand cmd) {
        return Commands.literal(cmd.getName())
                .requires(src -> src.hasPermission(cmd.getPermissionLevel())
                        && (cmd.isConsoleAllowed() || src.getEntity() != null))
                // Variant with optional trailing arguments
                .then(argsNode(cmd))
                // Variant with no arguments
                .executes(ctx -> cmd.executeRaw(new MinecraftCommandSender(ctx.getSource()), ""));
    }

    /**
     * Builds the greedy-string argument node carrying the raw tail. Every command
     * (built-in and Lua-registered) supplies token completions, which are applied
     * at the token under the cursor instead of replacing the whole argument tail.
     */
    static @NotNull RequiredArgumentBuilder<CommandSourceStack, String> argsNode(@NotNull ILuaTweakerCommand cmd) {
        RequiredArgumentBuilder<CommandSourceStack, String> argsNode =
                Commands.argument("args", StringArgumentType.greedyString());
        argsNode = argsNode.suggests((ctx, builder) -> {
            MinecraftCommandSender sender = new MinecraftCommandSender(ctx.getSource());
            return CommandSuggestionSupport.apply(builder,
                    cmd.suggest(sender, builder.getRemaining()));
        });
        return argsNode.executes(ctx -> {
            String raw = StringArgumentType.getString(ctx, "args");
            return cmd.executeRaw(new MinecraftCommandSender(ctx.getSource()), raw);
        });
    }

    /** Builds nested literals for a path; the deepest literal carries the args node. */
    static @NotNull LiteralArgumentBuilder<CommandSourceStack> luaPathNode(@NotNull ILuaTweakerCommand cmd,
                                                                           @NotNull String[] segments,
                                                                           int index) {
        LiteralArgumentBuilder<CommandSourceStack> literal = Commands.literal(segments[index]);
        if (index == segments.length - 1) {
            // Live permission/console gate on the leaf command: hidden from tab-complete
            // and rejected at parse time for unauthorized senders (the wrapper re-checks at
            // execution time too). Leaf nodes stay live across reloads because the wrapper
            // resolves the current definition on every check.
            return literal
                    .requires(src -> canUseLuaCommand(src, cmd))
                    .then(argsNode(cmd))
                    .executes(ctx -> cmd.executeRaw(new MinecraftCommandSender(ctx.getSource()), ""));
        }
        // Shared namespace segments (e.g. /shop for shop/buy and shop/list) cannot carry
        // one command's permission gate, otherwise the first registered sibling would hide
        // every other mod's children under the same root. Each leaf enforces its own gate.
        // Parent segments stay executable so a bare /shop prints a usage hint instead of
        // Brigadier's "Incorrect argument for command".
        return literal
                .executes(ctx -> {
                    new MinecraftCommandSender(ctx.getSource()).sendError(
                            "Usage: /" + String.join(" ", Arrays.copyOf(segments, index + 1)) + " <subcommand>");
                    return 0;
                })
                .then(luaPathNode(cmd, segments, index + 1));
    }

    /**
     * Reads the command's CURRENT permission level and console rule (Lua definitions
     * resolve live, so reloads apply without re-registering nodes). Never throws:
     * a broken lookup fails closed.
     */
    private static boolean canUseLuaCommand(@NotNull CommandSourceStack src, @NotNull ILuaTweakerCommand cmd) {
        try {
            if (cmd instanceof LuaCommandWrapper lua && !lua.isRegistered()) {
                return false;
            }
            MinecraftCommandSender sender = new MinecraftCommandSender(src);
            return sender.hasPermission(cmd.getPermissionLevel())
                    && (cmd.isConsoleAllowed() || sender.isPlayer());
        } catch (LuaException | IllegalStateException e) {
            // Fails closed: an unreadable definition must never expose the command.
            return false;
        }
    }

    /**
     * First prefix of {@code path} that is already taken by another command, or the
     * whole path when nothing collides. Used for the loud collision message.
     */
    static @NotNull String firstOccupiedPrefix(@NotNull String path, @NotNull Set<String> occupied) {
        StringBuilder prefix = new StringBuilder();
        for (String segment : path.split("/")) {
            if (prefix.length() > 0) {
                prefix.append('/');
            }
            prefix.append(segment);
            if (occupied.contains(prefix.toString())) {
                return prefix.toString();
            }
        }
        return path;
    }
}

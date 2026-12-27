package com.luatweaker.common.command;

import com.luatweaker.api.command.ILuaTweakerCommand;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.command.CommandDefinition;
import com.luatweaker.command.CommandRejectionRegistry;
import com.luatweaker.command.CommandServiceImpl;
import com.luatweaker.command.LuaCommandWrapper;
import com.luatweaker.common.command.core.*;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Central Brigadier command registry for LuaTweaker.
 *
 * <p>Built-in commands live under {@code /luatweaker} (alias: {@code /lt}).
 * Commands registered by Lua mods (via {@code Commands:Register}) become
 * TOP-LEVEL Brigadier commands with no prefix, e.g. {@code /hello} or the
 * nested {@code /shop buy}. They are checked against already-occupied names
 * (vanilla commands, other mods) at build time and rejected loudly on
 * collision.</p>
 *
 * <p>Minecraft creates a fresh {@code Commands} (and therefore a fresh
 * {@code CommandDispatcher}) on every resource reload and fires
 * {@code RegisterCommandsEvent} again. The registry below tracks the dispatcher
 * it built last: a new dispatcher clears per-dispatcher bookkeeping and
 * registers every live Lua command again, so Lua commands survive reloads.</p>
 */
public final class LuaTweakerCommandRegistry {

    /** All built-in sub-commands. Read-only after construction. */
    private final List<ILuaTweakerCommand> commands = new ArrayList<>();

    /**
     * Lua paths already live in the CURRENT dispatcher. A changed definition
     * needs no work — wrappers resolve definitions live; only brand-new paths
     * consume new Brigadier nodes. Reset whenever a new dispatcher is built.
     */
    private final Set<String> registeredLuaPaths = new HashSet<>();

    private final ReentrantLock registryLock = new ReentrantLock();

    private final File luaRoot;

    /** The dispatcher last built by {@link #build(CommandDispatcher)}. */
    private CommandDispatcher<CommandSourceStack> builtDispatcher;

    public LuaTweakerCommandRegistry(File luaRoot) {
        this.luaRoot = luaRoot;
        registerCoreCommands();
    }

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------

    private void registerCoreCommands() {
        // HelpCommand is registered last so it can reference the full list
        register(new ReloadCommand());
        register(new HandCommand());
        register(new SyntaxCommand(luaRoot));
        register(new ListCommand(luaRoot));
        register(new DebugCommand());
        register(new DoctorCommand());
        register(new GuiCommand());
        register(new DimensionCommand());
        register(new TeleportCommand());
        register(new SpawnCommand());
        // Help must come last so the list snapshot it captures is complete
        register(new HelpCommand(Collections.unmodifiableList(commands)));
    }

    /**
     * Register an additional command.
     * Call this before {@link #build(CommandDispatcher)} is invoked.
     */
    public void register(ILuaTweakerCommand command) {
        commands.add(command);
    }

    // -------------------------------------------------------------------------
    // Brigadier wiring
    // -------------------------------------------------------------------------

    /**
     * Builds and registers the full {@code /luatweaker} (+ {@code /lt}) command
     * tree and all Lua-registered top-level commands into Brigadier. Call from a
     * {@code RegisterCommandsEvent} handler or after a reload.
     *
     * <p>Idempotent for the same dispatcher: the core tree is only built once and
     * existing Lua paths are skipped (their wrappers resolve definitions live).
     * A different dispatcher (Minecraft creates a new one on every reload) resets
     * the per-dispatcher path/rejection bookkeeping and registers every live Lua
     * command again.</p>
     */
    public void build(CommandDispatcher<CommandSourceStack> dispatcher) {
        registryLock.lock();
        try {
            if (!dispatcher.equals(builtDispatcher)) {
                builtDispatcher = dispatcher;
                registeredLuaPaths.clear();
                CommandRejectionRegistry.clearAll();
                registerCoreTree(dispatcher);
            }
            registerLuaCommands(dispatcher);
        } finally {
            registryLock.unlock();
        }
    }

    private void registerCoreTree(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root =
                Commands.literal("luatweaker");
        for (ILuaTweakerCommand cmd : commands) {
            root.then(BrigadierNodeFactory.subCommand(cmd));
        }
        dispatcher.register(root);

        // Alias: /lt
        LiteralArgumentBuilder<CommandSourceStack> alias =
                Commands.literal("lt");
        for (ILuaTweakerCommand cmd : commands) {
            alias.then(BrigadierNodeFactory.subCommand(cmd));
        }
        dispatcher.register(alias);
    }

    // -------------------------------------------------------------------------
    // Lua-registered top-level commands
    // -------------------------------------------------------------------------

    /**
     * Registers every Lua command (primary paths + aliases) at the dispatcher
     * root. Names already occupied by vanilla or other mods are skipped with a
     * loud error instead of silently overwriting them.
     *
     * <p>On a fresh dispatcher every live path is registered. On the same
     * dispatcher paths registered by an earlier cycle are skipped quietly (their
     * wrappers resolve definitions live, so changed handlers already work); only
     * brand-new paths consume dispatcher nodes. Same-cycle duplicates and
     * vanilla collisions stay loud.</p>
     */
    private void registerLuaCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        Object service = LuaServiceRegistry.get("CommandServiceImpl");
        if (!(service instanceof CommandServiceImpl commandService)) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    "Lua command registration skipped: CommandServiceImpl is not registered.");
            return;
        }

        Set<String> occupied = new HashSet<>();
        dispatcher.getRoot().getChildren().forEach(node -> occupied.add(node.getName()));
        Set<String> justAdded = new HashSet<>();

        for (CommandDefinition def : commandService.getSnapshot()) {
            for (String path : allPathsOf(def)) {
                registerLuaPath(dispatcher, occupied, justAdded, def, path);
            }
        }
    }

    /**
     * All registrable paths for one definition, primary path first. Pure string
     * logic (no Brigadier/Minecraft touch) so reload diffing stays unit-testable.
     */
    static List<String> allPathsOf(CommandDefinition def) {
        List<String> paths = new ArrayList<>(def.aliases().size() + 1);
        paths.add(def.name());
        paths.addAll(def.aliases());
        return paths;
    }

    /** Outcome of the reload-diff for one candidate path. */
    enum PathDecision {
        /** Fresh path: build Brigadier nodes now. */
        REGISTER,
        /** Live from an earlier cycle: skip quietly, wrapper resolves the new handler. */
        SKIP_ALREADY_LIVE,
        /** Same snapshot registers it twice: loud duplicate, keep the first. */
        REJECT_DUPLICATE_THIS_CYCLE,
        /** A prefix is taken by vanilla/another mod: loud, skip. */
        REJECT_OCCUPIED
    }

    /**
     * Pure reload-diff for one candidate path. Priority: same-cycle duplicates
     * stay loud (a mod typo must not vanish), previous-cycle paths skip quietly,
     * own live roots merge quietly (a new sibling under our own earlier-cycle
     * root extends it instead of colliding), everything else occupied stays loud.
     */
    static PathDecision decidePath(String path, Set<String> occupied, Set<String> justAdded,
                                   Set<String> registeredLuaPaths) {
        if (justAdded.contains(path)) {
            return PathDecision.REJECT_DUPLICATE_THIS_CYCLE;
        }
        if (registeredLuaPaths.contains(path)) {
            return PathDecision.SKIP_ALREADY_LIVE;
        }
        String[] segments = path.split("/");
        StringBuilder prefix = new StringBuilder();
        for (String segment : segments) {
            if (prefix.length() > 0) { prefix.append('/'); }
            prefix.append(segment);
            if (prefix.indexOf("/") < 0 && isOwnLiveRoot(prefix.toString(), registeredLuaPaths)) {
                continue;
            }
            if (occupied.contains(prefix.toString())) {
                return PathDecision.REJECT_OCCUPIED;
            }
        }
        return PathDecision.REGISTER;
    }

    /**
     * Whether a root literal was registered by Lua in an earlier cycle (i.e. it
     * is the first segment of a live Lua path). Merging a new sibling under it
     * is safe; stepping into a vanilla/foreign root is not. Pure string logic
     * so reload diffing stays unit-testable.
     */
    static boolean isOwnLiveRoot(String root, Set<String> registeredLuaPaths) {
        for (String live : registeredLuaPaths) {
            if (live.equals(root) || live.startsWith(root + "/")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Registers one command path (primary or alias) as nested literals. Every
     * prefix level is checked against occupied paths so two commands sharing a
     * root (e.g. {@code shop/buy} and {@code shop/list}) coexist, while a path
     * stepping into an existing command is rejected loudly.
     */
    private void registerLuaPath(CommandDispatcher<CommandSourceStack> dispatcher,
                                 Set<String> occupied,
                                 Set<String> justAdded,
                                 CommandDefinition def,
                                 String path) {
        PathDecision decision = decidePath(path, occupied, justAdded, registeredLuaPaths);
        if (decision == PathDecision.SKIP_ALREADY_LIVE) {
            return;
        }
        if (decision == PathDecision.REJECT_DUPLICATE_THIS_CYCLE) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    "Lua command '/" + path + "' from mod '" + def.modId()
                            + "' NOT registered: registered twice in the same load cycle.");
            return;
        }
        if (decision == PathDecision.REJECT_OCCUPIED) {
            String occupiedPrefix = BrigadierNodeFactory.firstOccupiedPrefix(path, occupied);
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    "Lua command '/" + path + "' from mod '" + def.modId()
                            + "' NOT registered: '/" + occupiedPrefix
                            + "' is already taken by another command. Rename it to avoid conflicts.");
            CommandRejectionRegistry.mark(path, "'/" + occupiedPrefix + "' is already taken");
            return;
        }

        LuaCommandWrapper wrapper = new LuaCommandWrapper(path);
        dispatcher.register(BrigadierNodeFactory.luaPathNode(wrapper, path.split("/"), 0));
        occupied.add(path);
        justAdded.add(path);
        registeredLuaPaths.add(path);
        CommandRejectionRegistry.clearPath(path);
    }
}

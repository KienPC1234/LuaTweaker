package com.luatweaker.command;

import com.luatweaker.api.command.ICommandService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import static com.luatweaker.command.CommandDefinitionParser.REGISTER_PREFIX;
import static com.luatweaker.command.CommandDefinitionParser.REJECTED_BY_MOD_INFIX;

/**
 * Server-side command registry shared across ALL Lua engines (startup, reloads).
 *
 * <p>Like the event bus, the registry map is static and survives engine reloads:
 * {@code /lt reload} builds a new engine and re-runs {@code main.lua}, which
 * re-registers every command with the new engine's handler. The shared map is
 * cleared at the start of every load cycle (see {@link #clear()} call sites in
 * the platform bootstrap) so commands of disabled/removed mods do not linger.</p>
 *
 * <p>Conflict policy (clear registration, no silent shadowing):</p>
 * <ul>
 *   <li>Reserved top-level names (core {@code /lt} tree + vanilla commands) are rejected.</li>
 *   <li>A mod re-registering its own command REPLACES the previous definition (reload-safe).</li>
 *   <li>A different mod claiming an existing name, path, alias or a conflicting prefix is
 *       rejected loudly.</li>
 *   <li>Collisions with vanilla commands are caught at Brigadier build time and marked in
 *       {@link CommandRejectionRegistry} so help/doctor do not present them as live.</li>
 * </ul>
 *
 * <p>Ownership is resolved from {@link CommandOwnership#currentLoadingMod()} (the Java-side
 * loading stack). Commands may only be registered/unregistered while their owning mod is
 * loading ({@code main.lua} / {@code OnEnable}); runtime calls are rejected so a script
 * cannot spoof the global {@code mod} table and take over another mod's commands.</p>
 */
public class CommandServiceImpl implements ICommandService {

    /**
     * Every registered path (primary names AND aliases) maps to its definition.
     * Aliases resolve like primary names, so a foreign mod can never claim a
     * path that is already an alias of another mod.
     */
    private static final Map<String, CommandDefinition> COMMANDS = new ConcurrentHashMap<>();

    private static final ReentrantLock REGISTRY_LOCK = new ReentrantLock();

    private final ILuaEngine engine;

    public CommandServiceImpl(@NotNull ILuaEngine engine) {
        this.engine = engine;
    }

    /** @return the current definition for a command path (primary name or alias), or null. */
    public static @Nullable CommandDefinition get(@NotNull String path) {
        return COMMANDS.get(path);
    }

    /**
     * @return the live definition for a path, or null when the path is unknown or was rejected
     * at Brigadier build time.
     */
    public static @Nullable CommandDefinition getLive(@NotNull String path) {
        return CommandRejectionRegistry.isRejected(path) ? null : COMMANDS.get(path);
    }

    /** @return all registered Lua commands (primary names only) sorted by path. */
    public static @NotNull List<CommandDefinition> getSnapshot() {
        REGISTRY_LOCK.lock();
        try {
            Map<String, CommandDefinition> byName = new ConcurrentHashMap<>();
            for (CommandDefinition def : COMMANDS.values()) {
                byName.putIfAbsent(def.name(), def);
            }
            List<CommandDefinition> list = new ArrayList<>(byName.values());
            list.sort(Comparator.comparing(CommandDefinition::name));
            return List.copyOf(list);
        } finally {
            REGISTRY_LOCK.unlock();
        }
    }

    /** Removes every Lua command registration (called at the start of each load cycle). */
    public static void clear() {
        REGISTRY_LOCK.lock();
        try {
            COMMANDS.clear();
            CommandOwnership.clear();
            CommandRejectionRegistry.clearAll();
        } finally {
            REGISTRY_LOCK.unlock();
        }
    }

    @Override
    public boolean register(@NotNull String name, @NotNull ILuaTable definition) {
        REGISTRY_LOCK.lock();
        try {
            String modId = CommandOwnership.currentLoadingMod();
            ILuaValue ownerTable = CommandOwnership.currentModTable(engine);
            if (rejectInvalidRegisterContext(name, modId, ownerTable)) {
                return false;
            }

            if (!CommandPathValidator.isValidPath(name)) {
                LuaTweakerLog.get().error(LogStage.COMMAND,
                        REGISTER_PREFIX + name + REJECTED_BY_MOD_INFIX + modId + "': invalid path (segments of lowercase letters, digits, underscores or colons, max "
                                + CommandPathValidator.NAME_MAX_LENGTH + " chars each, max "
                                + CommandPathValidator.PATH_MAX_DEPTH + " levels, max "
                                + CommandPathValidator.PATH_MAX_LENGTH + " chars total).");
                return false;
            }

            if (CommandPathValidator.isReservedPath(name)) {
                LuaTweakerLog.get().error(LogStage.COMMAND,
                        REGISTER_PREFIX + name + REJECTED_BY_MOD_INFIX + modId
                                + "': name is reserved (built-in /lt tree or vanilla command).");
                return false;
            }

            CommandDefinition parsed = CommandDefinitionParser.parseDefinition(engine, modId, name, definition);
            if (parsed == null) {
                LuaTweakerLog.get().error(LogStage.COMMAND,
                        REGISTER_PREFIX + name + REJECTED_BY_MOD_INFIX + modId + "': invalid definition table.");
                return false;
            }

            List<String> stalePaths = CommandOwnership.stalePathsFor(
                    engine, COMMANDS, parsed.name(), ownerTable, modId);
            CommandOwnership.PathConflict conflict = CommandOwnership.findConflict(
                    engine, COMMANDS, parsed, ownerTable, modId, stalePaths);
            if (conflict != null) {
                LuaTweakerLog.get().error(LogStage.COMMAND,
                        REGISTER_PREFIX + name + REJECTED_BY_MOD_INFIX + modId + "': path '/"
                                + conflict.candidate() + "' conflicts with '/" + conflict.existing().name()
                                + "' already registered by mod '" + conflict.existing().modId()
                                + "'. Use a mod-specific name to avoid conflicts.");
                return false;
            }

            removePaths(stalePaths);
            for (String path : CommandPathValidator.allPaths(parsed)) {
                COMMANDS.put(path, parsed);
                CommandOwnership.put(path, engine, ownerTable, modId);
                CommandRejectionRegistry.clearPath(path);
            }
            LuaTweakerLog.get().info(LogStage.COMMAND,
                    "Commands:Register '/" + name + "' by mod '" + modId + "' (op:" + parsed.permissionLevel()
                            + ", console:" + parsed.consoleAllowed()
                            + (parsed.aliases().isEmpty() ? "" : ", aliases: " + parsed.aliases())
                            + (parsed.suggestionProvider() == null ? "" : ", suggestions: yes")
                            + ")");
            return true;
        } finally {
            REGISTRY_LOCK.unlock();
        }
    }

    private static void removePaths(@NotNull List<String> paths) {
        for (String path : paths) {
            COMMANDS.remove(path);
            CommandOwnership.remove(path);
            CommandRejectionRegistry.clearPath(path);
        }
    }

    private static boolean rejectInvalidRegisterContext(@NotNull String name, @Nullable String modId,
                                                        @Nullable ILuaValue ownerTable) {
        if (modId == null) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name
                            + "') rejected: no owning mod loading context. Register commands from main.lua or mod.OnEnable().");
            return true;
        }
        if (ownerTable == null) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name + "') rejected: mod context table is missing.");
            return true;
        }
        return false;
    }

    @Override
    public boolean unregister(@NotNull String name) {
        REGISTRY_LOCK.lock();
        try {
            String modId = CommandOwnership.currentLoadingMod();
            ILuaValue ownerTable = CommandOwnership.currentModTable(engine);
            if (modId == null || ownerTable == null) {
                LuaTweakerLog.get().error(LogStage.COMMAND,
                        "Commands:Unregister('" + name
                                + "') rejected: no owning mod loading context. Call it from main.lua or mod.OnEnable().");
                return false;
            }
            CommandDefinition existing = COMMANDS.get(name);
            if (existing == null) {
                LuaTweakerLog.get().warn(LogStage.COMMAND,
                        "Commands:Unregister('" + name + "') ignored: not registered.");
                return false;
            }
            if (!CommandOwnership.sameOwner(engine, name, ownerTable, modId)) {
                LuaTweakerLog.get().error(LogStage.COMMAND,
                        "Commands:Unregister('" + name + "') rejected: owned by mod '" + existing.modId()
                                + "', caller '" + modId + "'.");
                return false;
            }
            // Resolve aliases to the primary name first: the definition is stored
            // under its primary, so removing by an alias name would match nothing
            // and falsely report success.
            String primary = existing.name();
            List<String> removedPaths = new ArrayList<>();
            COMMANDS.entrySet().removeIf(entry -> {
                if (entry.getValue().name().equals(primary)) {
                    removedPaths.add(entry.getKey());
                    return true;
                }
                return false;
            });
            for (String path : removedPaths) {
                CommandOwnership.remove(path);
                CommandRejectionRegistry.clearPath(path);
            }
            LuaTweakerLog.get().info(LogStage.COMMAND,
                    "Commands:Unregister '" + primary + "' by mod '" + modId + "'."
                            + (primary.equals(name) ? "" : " (via alias '" + name + "')"));
            return true;
        } finally {
            REGISTRY_LOCK.unlock();
        }
    }
}

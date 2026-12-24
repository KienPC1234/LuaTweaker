package com.luatweaker.command;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.mod.LuaModContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ownership bookkeeping for registered command paths: resolves the current
 * loading mod from the Java-side stack, stores the owning mod table per path,
 * and detects exact/prefix conflicts against existing registrations.
 */
final class CommandOwnership {

    private record Owner(ILuaEngine engine, ILuaValue table, String modId) {}

    record PathConflict(String candidate, CommandDefinition existing) {}

    private static final Map<String, Owner> OWNERS = new ConcurrentHashMap<>();

    private CommandOwnership() {}

    static void clear() {
        OWNERS.clear();
    }

    static void put(@NotNull String path, @NotNull ILuaEngine engine, @NotNull ILuaValue table,
                    @NotNull String modId) {
        OWNERS.put(path, new Owner(engine, table, modId));
    }

    static void remove(@NotNull String path) {
        OWNERS.remove(path);
    }

    /** The trustworthy Java-side mod id of the mod currently loading, or null outside load. */
    static @Nullable String currentLoadingMod() {
        return LuaModContext.currentLoadingMod();
    }

    /** The live {@code mod}/{@code Mod} table object, used for ownership identity checks. */
    static @Nullable ILuaValue currentModTable(@NotNull ILuaEngine engine) {
        ILuaValue value = engine.getGlobalEnvironment().rawget("mod");
        if (value == null || value.isNil()) {
            value = engine.getGlobalEnvironment().rawget("Mod");
        }
        return value != null && !value.isNil() && value.isTable() ? value : null;
    }

    /**
     * Same engine: only the exact table object that registered may replace/unregister
     * (no ILuaEngine overrides equals, so table.equals is reference identity). A new
     * engine (reload) is matched by the declarative mod id instead.
     */
    static boolean sameOwner(@NotNull ILuaEngine engine, @NotNull String path,
                             @Nullable ILuaValue callerTable, @Nullable String callerModId) {
        if (callerTable == null) {
            return false;
        }
        Owner owner = OWNERS.get(path);
        if (owner == null) {
            return false;
        }
        if (owner.engine().equals(engine)) {
            return owner.table().equals(callerTable);
        }
        return callerModId != null && callerModId.equals(owner.modId());
    }

    /**
     * Paths of the previous definition with the same primary name when the same owner
     * re-registers. They are skipped during conflict checks and removed before storing
     * the new definition, so dropping or renaming an alias never leaves stale paths.
     */
    static @NotNull List<String> stalePathsFor(@NotNull ILuaEngine engine,
                                               @NotNull Map<String, CommandDefinition> commands,
                                               @NotNull String primary,
                                               @Nullable ILuaValue ownerTable,
                                               @Nullable String modId) {
        List<String> stale = new ArrayList<>();
        for (Map.Entry<String, CommandDefinition> entry : commands.entrySet()) {
            if (entry.getValue().name().equals(primary)
                    && sameOwner(engine, entry.getKey(), ownerTable, modId)) {
                stale.add(entry.getKey());
            }
        }
        return stale;
    }

    /**
     * Finds the first existing path that conflicts (equal or slash-prefix) with any
     * path of {@code parsed}, ignoring the owner's own paths that are about to be
     * replaced ({@code stalePaths}). Returns null when every candidate path is free.
     */
    static @Nullable PathConflict findConflict(@NotNull ILuaEngine engine,
                                               @NotNull Map<String, CommandDefinition> commands,
                                               @NotNull CommandDefinition parsed,
                                               @Nullable ILuaValue ownerTable,
                                               @Nullable String modId,
                                               @NotNull List<String> stalePaths) {
        for (String candidate : CommandPathValidator.allPaths(parsed)) {
            for (Map.Entry<String, CommandDefinition> entry : commands.entrySet()) {
                String existingPath = entry.getKey();
                boolean conflicting = !stalePaths.contains(existingPath)
                        && CommandPathValidator.pathsConflict(candidate, existingPath);
                boolean ownSamePrimary = conflicting
                        && sameOwner(engine, existingPath, ownerTable, modId)
                        && entry.getValue().name().equals(parsed.name());
                if (conflicting && !ownSamePrimary) {
                    return new PathConflict(candidate, entry.getValue());
                }
            }
        }
        return null;
    }
}

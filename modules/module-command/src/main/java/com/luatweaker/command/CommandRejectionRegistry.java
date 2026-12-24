package com.luatweaker.command;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records paths that were accepted by {@link CommandServiceImpl} but rejected
 * when the platform Brigadier tree was built (vanilla/foreign-root collision),
 * plus the live/rejected path views used by wrappers, help and doctor.
 */
public final class CommandRejectionRegistry {

    private static final Map<String, String> REJECTED = new ConcurrentHashMap<>();

    private CommandRejectionRegistry() {}

    /** Records a path the Brigadier tree refused. */
    public static void mark(@NotNull String path, @NotNull String reason) {
        REJECTED.put(path, reason);
    }

    /** Clears a rejection marker for one path (for example after a fresh dispatcher accepts it). */
    public static void clearPath(@NotNull String path) {
        REJECTED.remove(path);
    }

    /** Clears every rejection marker (called at the start of a new dispatcher build). */
    public static void clearAll() {
        REJECTED.clear();
    }

    public static boolean isRejected(@NotNull String path) {
        return REJECTED.containsKey(path);
    }

    /** @return snapshot of rejected paths mapped to their rejection reason. */
    public static @NotNull Map<String, String> snapshot() {
        return Map.copyOf(REJECTED);
    }

    /** Live paths (primary + aliases, in definition order) of one definition. */
    public static @NotNull List<String> livePaths(@NotNull CommandDefinition def) {
        List<String> live = new ArrayList<>();
        for (String path : CommandPathValidator.allPaths(def)) {
            if (CommandServiceImpl.get(path) != null && !isRejected(path)) {
                live.add(path);
            }
        }
        return List.copyOf(live);
    }

    /** Whether at least one path of the definition is actually live on the dispatcher. */
    public static boolean isDefinitionLive(@NotNull CommandDefinition def) {
        for (String path : CommandPathValidator.allPaths(def)) {
            if (CommandServiceImpl.get(path) != null && !isRejected(path)) {
                return true;
            }
        }
        return false;
    }

    /** Rejected paths of one definition (primary + aliases), in definition order. */
    public static @NotNull List<String> rejectedPathsOf(@NotNull CommandDefinition def) {
        List<String> rejected = new ArrayList<>();
        for (String path : CommandPathValidator.allPaths(def)) {
            if (isRejected(path)) {
                rejected.add(path);
            }
        }
        return List.copyOf(rejected);
    }
}

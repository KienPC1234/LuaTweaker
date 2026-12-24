package com.luatweaker.common.command.core;

import com.luatweaker.common.CommonServerHolder;
import com.luatweaker.common.command.CommandSuggestionSupport;
import com.luatweaker.core.mod.LuaModManager;
import com.luatweaker.core.mod.ModSummary;
import com.luatweaker.dimension.DimensionServiceImpl;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Shared candidate sources for the built-in {@code /lt} command suggestions. */
final class CoreCommandSuggestions {

    static final List<String> PHASES = List.of("server", "client", "startup");
    static final List<String> RELOAD_MODES = List.of("data", "resources", "all");
    static final List<String> DEBUG_MODES = List.of("on", "off");
    static final List<String> GUI_MODES = List.of("jei");
    private static final String LIST_SUBCOMMAND = "list";
    static final List<String> DIMENSION_SUBCOMMANDS = List.of(LIST_SUBCOMMAND, "info", "tp", "bench");
    static final List<String> SPAWN_SUBCOMMANDS = List.of(LIST_SUBCOMMAND, "clear", "test", "spawn");

    private CoreCommandSuggestions() {
    }

    static @NotNull List<String> phaseAndModIds(@NotNull File luaRoot) {
        List<String> values = new ArrayList<>(PHASES);
        for (ModSummary summary : LuaModManager.listModSummaries(luaRoot)) {
            values.add(summary.id());
        }
        return List.copyOf(values);
    }

    static @NotNull List<String> dimensionIds() {
        DimensionServiceImpl dimension = CoreCommandContext.dimensionService();
        return dimension != null ? dimension.getDimensionIds() : List.of();
    }

    static @NotNull List<String> suggestDimension(@NotNull String typedTail) {
        int index = CommandSuggestionSupport.completingIndex(typedTail);
        if (index == 0) {
            return DIMENSION_SUBCOMMANDS;
        }
        String subcommand = CommandSuggestionSupport.tokens(typedTail).get(0);
        if (index == 1 && !LIST_SUBCOMMAND.equals(subcommand)) {
            return dimensionIds();
        }
        if (index == 2 && "tp".equals(subcommand)) {
            return onlinePlayerNames();
        }
        return List.of();
    }

    static @NotNull List<String> suggestTeleport(@NotNull String typedTail) {
        return suggestDimension("tp " + typedTail);
    }

    static @NotNull List<String> suggestSpawn(@NotNull String typedTail) {
        int index = CommandSuggestionSupport.completingIndex(typedTail);
        if (index == 0) {
            return SPAWN_SUBCOMMANDS;
        }
        String subcommand = CommandSuggestionSupport.tokens(typedTail).get(0);
        if (index == 1 && (LIST_SUBCOMMAND.equals(subcommand) || "clear".equals(subcommand)
                || "test".equals(subcommand))) {
            return dimensionIds();
        }
        if (index == 1 && "spawn".equals(subcommand)) {
            return entityIds();
        }
        return List.of();
    }

    static @NotNull List<String> onlinePlayerNames() {
        MinecraftServer server = CommonServerHolder.get();
        if (server == null) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            names.add(player.getGameProfile().getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return List.copyOf(names);
    }

    static @NotNull List<String> entityIds() {
        return BuiltInRegistries.ENTITY_TYPE.keySet().stream()
                .map(ResourceLocation::toString)
                .sorted()
                .toList();
    }
}

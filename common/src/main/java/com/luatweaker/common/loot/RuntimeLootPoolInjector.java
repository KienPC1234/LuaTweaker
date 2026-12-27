package com.luatweaker.common.loot;

import com.luatweaker.loot.LootServiceImpl;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootPool;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared additive loot-pool builder for both NeoForge ({@code LootTableLoadEvent})
 * and Fabric ({@code LootTableEvents.MODIFY}).
 *
 * <p>Appending new {@link LootPool}s preserves vanilla and modded drops instead of
 * overwriting the entire loot table JSON file.</p>
 */
public final class RuntimeLootPoolInjector {

    private static final String ENTITIES_PREFIX = "entities/";
    private static final String FISHING_PREFIX = "gameplay/fishing/";
    private static final String MINECRAFT_NAMESPACE = "minecraft";

    private RuntimeLootPoolInjector() {
    }

    /**
     * Pure helper: converts a loot table location such as
     * {@code minecraft:entities/zombie} into the mob registry key
     * {@code minecraft:zombie}, or returns {@code null} when the table is not an entity table.
     */
    @Nullable
    public static String resolveEntityIdFromTable(@NotNull String namespace, @NotNull String path) {
        if (!path.startsWith(ENTITIES_PREFIX) || path.length() <= ENTITIES_PREFIX.length()) {
            return null;
        }
        return namespace + ":" + path.substring(ENTITIES_PREFIX.length());
    }

    /**
     * Pure helper: maps a vanilla fishing subtable
     * ({@code minecraft:gameplay/fishing/fish|junk|treasure}) to the Lua API category name
     * ({@code FISH}, {@code JUNK}, {@code TREASURE}), or returns {@code null} otherwise.
     */
    @Nullable
    public static String resolveFishingCategory(@NotNull String namespace, @NotNull String path) {
        if (!MINECRAFT_NAMESPACE.equals(namespace) || !path.startsWith(FISHING_PREFIX)) {
            return null;
        }
        return switch (path.substring(FISHING_PREFIX.length())) {
            case "fish" -> "FISH";
            case "junk" -> "JUNK";
            case "treasure" -> "TREASURE";
            default -> null;
        };
    }

    /**
     * Pure helper: computes a chest table lookup key matching how Lua scripts register
     * chest loot (with or without explicit {@code minecraft:} namespace).
     */
    @NotNull
    public static String normalizeTableId(@NotNull String tableId) {
        return LootServiceImpl.normalizeId(tableId);
    }

    /**
     * Pure helper: converts a drop chance (0.0-1.0) to a positive integer loot weight.
     */
    public static int chanceToWeight(double chance) {
        double clamped = Math.max(0.0, Math.min(1.0, chance));
        return Math.max(1, (int) Math.floor(clamped * 100.0 + 1.0E-9));
    }

    @NotNull
    public static List<LootPool.Builder> buildPoolsForTable(@NotNull ResourceLocation tableId,
                                                            @NotNull HolderLookup.Provider registries) {
        LootServiceImpl lootService = RuntimeLootRemovalMatcher.resolveLootService();
        if (lootService == null) {
            return List.of();
        }
        lootService.applyRemovalsToPending();

        List<LootPool.Builder> pools = new ArrayList<>();
        RuntimeLootPoolBuilders.appendMobPools(lootService, tableId, registries, pools);
        RuntimeLootPoolBuilders.appendChestPools(lootService, tableId, pools);
        RuntimeLootPoolBuilders.appendFishingPool(lootService, tableId, pools);
        return pools;
    }
}

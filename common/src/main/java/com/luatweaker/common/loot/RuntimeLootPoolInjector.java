package com.luatweaker.common.loot;

import com.luatweaker.loot.LootServiceImpl;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
    private static final int SINGLE_COUNT = 1;
    private static final double FULL_CHANCE = 1.0;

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
        return tableId.contains(":") ? tableId : MINECRAFT_NAMESPACE + ":" + tableId;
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
        appendMobPools(lootService, tableId, registries, pools);
        appendChestPools(lootService, tableId, pools);
        appendFishingPool(lootService, tableId, pools);
        return pools;
    }

    private static void appendMobPools(@NotNull LootServiceImpl lootService,
                                       @NotNull ResourceLocation tableId,
                                       @NotNull HolderLookup.Provider registries,
                                       @NotNull List<LootPool.Builder> out) {
        String entityId = resolveEntityIdFromTable(tableId.getNamespace(), tableId.getPath());
        if (entityId == null) {
            return;
        }
        List<LootServiceImpl.MobDropEntry> drops = lootService.getPendingMobDrops().get(entityId);
        if (drops == null || drops.isEmpty()) {
            return;
        }
        for (LootServiceImpl.MobDropEntry drop : drops) {
            LootPool.Builder pool = buildMobPool(drop, registries);
            if (pool != null) {
                out.add(pool);
            }
        }
    }

    private static LootPool.Builder buildMobPool(LootServiceImpl.MobDropEntry drop,
                                                 HolderLookup.Provider registries) {
        Item item = resolveItem(drop.itemId());
        if (item == null) {
            return null;
        }
        LootPoolSingletonContainer.Builder<?> entry = LootItem.lootTableItem(item);
        if (drop.minCount() != SINGLE_COUNT || drop.maxCount() != SINGLE_COUNT) {
            entry.apply(SetItemCountFunction.setCount(
                    UniformGenerator.between(drop.minCount(), drop.maxCount())));
        }
        if (drop.lootingBonus() > 0) {
            entry.apply(EnchantedCountIncreaseFunction.lootingMultiplier(
                    registries, UniformGenerator.between(0.0F, drop.lootingBonus())));
        }
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .add(entry);
        if (drop.chance() < FULL_CHANCE) {
            pool.when(LootItemRandomChanceCondition.randomChance((float) drop.chance()));
        }
        return pool;
    }

    private static void appendChestPools(@NotNull LootServiceImpl lootService,
                                         @NotNull ResourceLocation tableId,
                                         @NotNull List<LootPool.Builder> out) {
        String fullId = tableId.toString();
        for (var entry : lootService.getPendingChestLoot().entrySet()) {
            if (!normalizeTableId(entry.getKey()).equals(fullId)) {
                continue;
            }
            for (LootServiceImpl.ChestLootEntry loot : entry.getValue()) {
                LootPool.Builder pool = buildChestPool(loot);
                if (pool != null) {
                    out.add(pool);
                }
            }
        }
    }

    private static LootPool.Builder buildChestPool(LootServiceImpl.ChestLootEntry loot) {
        Item item = resolveItem(loot.itemId());
        if (item == null) {
            return null;
        }
        LootPoolSingletonContainer.Builder<?> itemEntry = LootItem.lootTableItem(item);
        if (loot.minCount() != SINGLE_COUNT || loot.maxCount() != SINGLE_COUNT) {
            itemEntry.apply(SetItemCountFunction.setCount(
                    UniformGenerator.between(loot.minCount(), loot.maxCount())));
        }
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .add(itemEntry);
        if (loot.chance() < FULL_CHANCE) {
            pool.when(LootItemRandomChanceCondition.randomChance((float) loot.chance()));
        }
        return pool;
    }

    private static void appendFishingPool(@NotNull LootServiceImpl lootService,
                                          @NotNull ResourceLocation tableId,
                                          @NotNull List<LootPool.Builder> out) {
        String category = resolveFishingCategory(tableId.getNamespace(), tableId.getPath());
        if (category == null) {
            return;
        }
        List<LootServiceImpl.FishingLootEntry> allFishing = lootService.getPendingFishingLoot();
        if (allFishing.isEmpty()) {
            return;
        }
        LootPool.Builder pool = null;
        for (LootServiceImpl.FishingLootEntry loot : allFishing) {
            if (!category.equals(loot.category())) {
                continue;
            }
            Item item = resolveItem(loot.itemId());
            if (item == null) {
                continue;
            }
            if (pool == null) {
                pool = LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F));
            }
            pool.add(LootItem.lootTableItem(item).setWeight(chanceToWeight(loot.chance())));
        }
        if (pool != null) {
            out.add(pool);
        }
    }

    @Nullable
    private static Item resolveItem(@NotNull String itemId) {
        ResourceLocation location = ResourceLocation.tryParse(itemId);
        if (location == null) {
            return null;
        }
        Optional<Item> resolved = BuiltInRegistries.ITEM.getOptional(location);
        return resolved.orElse(null);
    }
}

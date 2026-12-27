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

import java.util.List;
import java.util.Optional;

/**
 * Converts pending Lua loot registrations into additive {@link LootPool.Builder}s.
 */
final class RuntimeLootPoolBuilders {

    private static final int SINGLE_COUNT = 1;
    private static final double FULL_CHANCE = 1.0;

    private RuntimeLootPoolBuilders() {
    }

    static void appendMobPools(@NotNull LootServiceImpl lootService,
                               @NotNull ResourceLocation tableId,
                               @NotNull HolderLookup.Provider registries,
                               @NotNull List<LootPool.Builder> out) {
        String entityId = RuntimeLootPoolInjector.resolveEntityIdFromTable(
                tableId.getNamespace(), tableId.getPath());
        if (entityId == null) {
            return;
        }
        for (var entry : lootService.getPendingMobDrops().entrySet()) {
            if (!LootServiceImpl.normalizeId(entry.getKey()).equals(entityId)) {
                continue;
            }
            for (LootServiceImpl.MobDropEntry drop : entry.getValue()) {
                LootPool.Builder pool = buildMobPool(drop, registries);
                if (pool != null) {
                    out.add(pool);
                }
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

    static void appendChestPools(@NotNull LootServiceImpl lootService,
                                 @NotNull ResourceLocation tableId,
                                 @NotNull List<LootPool.Builder> out) {
        String fullId = tableId.toString();
        for (var entry : lootService.getPendingChestLoot().entrySet()) {
            if (!RuntimeLootPoolInjector.normalizeTableId(entry.getKey()).equals(fullId)) {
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

    static void appendFishingPool(@NotNull LootServiceImpl lootService,
                                  @NotNull ResourceLocation tableId,
                                  @NotNull List<LootPool.Builder> out) {
        String category = RuntimeLootPoolInjector.resolveFishingCategory(
                tableId.getNamespace(), tableId.getPath());
        if (category == null) {
            return;
        }
        List<LootServiceImpl.FishingLootEntry> allFishing = lootService.getPendingFishingLoot();
        if (allFishing.isEmpty()) {
            return;
        }
        LootPool.Builder pool = null;
        for (LootServiceImpl.FishingLootEntry loot : allFishing) {
            if (!category.equals(loot.category()) || loot.chance() <= 0.0) {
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
            pool.add(LootItem.lootTableItem(item).setWeight(RuntimeLootPoolInjector.chanceToWeight(loot.chance())));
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

package com.luatweaker.loot;

import com.luatweaker.api.loot.ILootService;

import java.util.List;
import java.util.Map;

/**
 * Applies recorded {@link LootServiceImpl.RemovalEntry removals} to the pending
 * additions so the emitted datapack JSON no longer contains the removed item.
 * Idempotent: safe to call both from the removal methods and again at apply
 * time (which also covers remove-before-add orderings).
 */
final class LootRemovalApplier {

    private static final String MOB_PREFIX = "mob:";
    private static final String CHEST_PREFIX = "chest:";
    private static final String BLOCK_PREFIX = "block:";

    private LootRemovalApplier() {}

    static void applyRemovals(List<LootServiceImpl.RemovalEntry> removals,
                              Map<String, List<LootServiceImpl.MobDropEntry>> mobDrops,
                              Map<String, List<LootServiceImpl.ChestLootEntry>> chestLoot,
                              Map<String, LootServiceImpl.BlockDropEntry> blockDrops) {
        for (LootServiceImpl.RemovalEntry removal : removals) {
            if (removal.targetId().startsWith(MOB_PREFIX)) {
                removeMobEntries(removal, mobDrops);
            } else if (removal.targetId().startsWith(CHEST_PREFIX)) {
                removeChestEntries(removal, chestLoot);
            } else if (removal.targetId().startsWith(BLOCK_PREFIX)) {
                removeBlockEntry(removal, blockDrops);
            }
        }
    }

    private static boolean matches(LootServiceImpl.RemovalEntry removal, String itemId) {
        String removedItem = LootServiceImpl.normalizeId(removal.itemId());
        return ILootService.WILDCARD_ITEM.equals(removedItem)
                || LootServiceImpl.normalizeId(itemId).equals(removedItem);
    }

    private static void removeMobEntries(LootServiceImpl.RemovalEntry removal,
                                         Map<String, List<LootServiceImpl.MobDropEntry>> mobDrops) {
        String entityId = LootServiceImpl.normalizeId(removal.targetId().substring(MOB_PREFIX.length()));
        mobDrops.entrySet().removeIf(entry -> {
            if (!LootServiceImpl.normalizeId(entry.getKey()).equals(entityId)) {
                return false;
            }
            entry.getValue().removeIf(drop -> matches(removal, drop.itemId()));
            return entry.getValue().isEmpty();
        });
    }

    private static void removeChestEntries(LootServiceImpl.RemovalEntry removal,
                                           Map<String, List<LootServiceImpl.ChestLootEntry>> chestLoot) {
        String tableId = LootServiceImpl.normalizeId(removal.targetId().substring(CHEST_PREFIX.length()));
        chestLoot.entrySet().removeIf(entry -> {
            if (!LootServiceImpl.normalizeId(entry.getKey()).equals(tableId)) {
                return false;
            }
            entry.getValue().removeIf(loot -> matches(removal, loot.itemId()));
            return entry.getValue().isEmpty();
        });
    }

    private static void removeBlockEntry(LootServiceImpl.RemovalEntry removal,
                                         Map<String, LootServiceImpl.BlockDropEntry> blockDrops) {
        String blockId = LootServiceImpl.normalizeId(removal.targetId().substring(BLOCK_PREFIX.length()));
        blockDrops.entrySet().removeIf(entry ->
                LootServiceImpl.normalizeId(entry.getKey()).equals(blockId)
                        && matches(removal, entry.getValue().itemId()));
    }
}

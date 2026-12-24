package com.luatweaker.loot;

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
        return com.luatweaker.api.loot.ILootService.WILDCARD_ITEM.equals(removal.itemId())
                || itemId.equals(removal.itemId());
    }

    private static void removeMobEntries(LootServiceImpl.RemovalEntry removal,
                                         Map<String, List<LootServiceImpl.MobDropEntry>> mobDrops) {
        String entityId = removal.targetId().substring(MOB_PREFIX.length());
        List<LootServiceImpl.MobDropEntry> drops = mobDrops.get(entityId);
        if (drops != null) {
            drops.removeIf(drop -> matches(removal, drop.itemId()));
            if (drops.isEmpty()) {
                mobDrops.remove(entityId, drops);
            }
        }
    }

    private static void removeChestEntries(LootServiceImpl.RemovalEntry removal,
                                           Map<String, List<LootServiceImpl.ChestLootEntry>> chestLoot) {
        String tableId = removal.targetId().substring(CHEST_PREFIX.length());
        List<LootServiceImpl.ChestLootEntry> entries = chestLoot.get(tableId);
        if (entries != null) {
            entries.removeIf(entry -> matches(removal, entry.itemId()));
            if (entries.isEmpty()) {
                chestLoot.remove(tableId, entries);
            }
        }
    }

    private static void removeBlockEntry(LootServiceImpl.RemovalEntry removal,
                                         Map<String, LootServiceImpl.BlockDropEntry> blockDrops) {
        String blockId = removal.targetId().substring(BLOCK_PREFIX.length());
        LootServiceImpl.BlockDropEntry entry = blockDrops.get(blockId);
        if (entry != null && matches(removal, entry.itemId())) {
            blockDrops.remove(blockId);
        }
    }
}

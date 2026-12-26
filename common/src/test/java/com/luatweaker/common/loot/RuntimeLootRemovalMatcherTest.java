package com.luatweaker.common.loot;

import com.luatweaker.api.loot.ILootService;
import com.luatweaker.loot.LootServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies shared runtime loot removal matching rules used on NeoForge and Fabric.
 */
class RuntimeLootRemovalMatcherTest {

    private static final String ZOMBIE_TARGET = "mob:minecraft:zombie";
    private static final String STONE_TARGET = "block:minecraft:stone";

    @Test
    void matchesExactTargetAndItem() {
        List<LootServiceImpl.RemovalEntry> removals = List.of(
                new LootServiceImpl.RemovalEntry(ZOMBIE_TARGET, "minecraft:rotten_flesh"));

        assertTrue(
                RuntimeLootRemovalMatcher.matchesRemoval(ZOMBIE_TARGET, "minecraft:rotten_flesh", removals),
                "exact target and item id must match the removal entry");
    }

    @Test
    void matchesWildcardItemOnSameTarget() {
        List<LootServiceImpl.RemovalEntry> removals = List.of(
                new LootServiceImpl.RemovalEntry(STONE_TARGET, ILootService.WILDCARD_ITEM));

        assertTrue(
                RuntimeLootRemovalMatcher.matchesRemoval(STONE_TARGET, "minecraft:cobblestone", removals),
                "wildcard removal must match any dropped item on the same target");
    }

    @Test
    void rejectsDifferentTargetOrItem() {
        List<LootServiceImpl.RemovalEntry> removals = List.of(
                new LootServiceImpl.RemovalEntry(ZOMBIE_TARGET, "minecraft:rotten_flesh"));

        assertFalse(
                RuntimeLootRemovalMatcher.matchesRemoval("mob:minecraft:skeleton", "minecraft:rotten_flesh", removals),
                "removal for zombie must never match drops from skeleton");
    }
}

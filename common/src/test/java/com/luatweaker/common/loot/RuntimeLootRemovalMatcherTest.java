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
    private static final String ROTTEN_FLESH = "minecraft:rotten_flesh";

    @Test
    void matchesExactTargetAndItem() {
        List<LootServiceImpl.RemovalEntry> removals = List.of(
                new LootServiceImpl.RemovalEntry(ZOMBIE_TARGET, ROTTEN_FLESH));

        assertTrue(
                RuntimeLootRemovalMatcher.matchesRemoval(ZOMBIE_TARGET, ROTTEN_FLESH, removals),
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
                new LootServiceImpl.RemovalEntry(ZOMBIE_TARGET, ROTTEN_FLESH));

        assertFalse(
                RuntimeLootRemovalMatcher.matchesRemoval("mob:minecraft:skeleton", ROTTEN_FLESH, removals),
                "removal for zombie must never match drops from skeleton");
    }

    @Test
    void normalizesUnnamespacedTargetAndItemIds() {
        List<LootServiceImpl.RemovalEntry> removals = List.of(
                new LootServiceImpl.RemovalEntry("mob:zombie", "rotten_flesh"));

        assertTrue(
                RuntimeLootRemovalMatcher.matchesRemoval(ZOMBIE_TARGET, ROTTEN_FLESH, removals),
                "bare ids must match their minecraft-namespaced runtime targets and items");
    }

    @Test
    void wildcardRemovalMatchesUnnamespacedRuntimeTarget() {
        List<LootServiceImpl.RemovalEntry> removals = List.of(
                new LootServiceImpl.RemovalEntry("block:stone", ILootService.WILDCARD_ITEM));

        assertTrue(
                RuntimeLootRemovalMatcher.matchesRemoval(STONE_TARGET, "minecraft:cobblestone", removals),
                "wildcard removal must match regardless of namespace on the target id");
    }
}

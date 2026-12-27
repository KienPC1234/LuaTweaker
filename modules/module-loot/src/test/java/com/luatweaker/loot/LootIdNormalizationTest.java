package com.luatweaker.loot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies namespace normalization for bare loot ids and removal matching across namespaces.
 */
class LootIdNormalizationTest {

    private static final String ZOMBIE = "minecraft:zombie";
    private static final String DIAMOND = "minecraft:diamond";

    private LootServiceImpl lootService;

    @BeforeEach
    void setup() {
        lootService = new LootServiceImpl();
    }

    @Test
    void removeMobDropMatchesUnnamespacedPendingAddition() {
        lootService.addMobDrop("zombie", "diamond", 1.0, 1, 1, 0);
        lootService.removeMobDrop(ZOMBIE, DIAMOND);

        assertTrue(lootService.getPendingMobDrops().isEmpty(),
            "removal with fully qualified ids must remove a drop registered with bare ids");
    }

    @Test
    void removeBlockDropMatchesUnnamespacedPendingAddition() {
        lootService.setBlockDrop("stone", "diamond", 0, null);
        lootService.removeBlockDrop("minecraft:stone", DIAMOND);

        assertTrue(lootService.getPendingBlockDrops().isEmpty(),
            "removal with fully qualified ids must remove a block override registered with bare ids");
    }

    @Test
    void normalizeIdDefaultsBareIdsToMinecraftNamespace() {
        assertEquals(ZOMBIE, LootServiceImpl.normalizeId("zombie"),
            "bare ids must default to the minecraft namespace");
    }

    @Test
    void normalizeIdTrimsQualifiedIdsAndKeepsNamespace() {
        assertEquals("mymod:ruby", LootServiceImpl.normalizeId(" mymod:ruby "),
            "qualified ids must keep their namespace after trimming");
    }

    @Test
    void normalizeIdPreservesWildcardItem() {
        assertEquals("*", LootServiceImpl.normalizeId("*"),
            "wildcard item ids must not be namespaced");
    }
}

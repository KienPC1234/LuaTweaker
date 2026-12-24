package com.luatweaker.loot;

import com.luatweaker.api.loot.ILootService;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Block-drop removal and wildcard clear semantics. */
class LootBlockAndClearRemovalTest {

    private static final String ZOMBIE = "minecraft:zombie";
    private static final String STONE = "minecraft:stone";
    private static final String DIAMOND = "minecraft:diamond";
    private static final String COBBLESTONE = "minecraft:cobblestone";
    private static final String DIRT = "minecraft:dirt";

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    private LootServiceImpl lootService;

    @BeforeEach
    void setup() {
        lootService = new LootServiceImpl();
    }

    @Test
    void removeBlockDropRemovesPendingOverride() {
        lootService.setBlockDrop(STONE, DIAMOND, 0, null);

        Assertions.assertAll("removing a block drop must remove the override and record the removal",
                () -> Assertions.assertTrue(lootService.removeBlockDrop(STONE, DIAMOND),
                        "removing a matching block drop must report true"),
                () -> Assertions.assertFalse(lootService.getPendingBlockDrops().containsKey(STONE),
                        "the pending block drop override must be gone"),
                () -> Assertions.assertEquals(List.of(new LootServiceImpl.RemovalEntry("block:" + STONE, DIAMOND)),
                        lootService.getPendingRemovals(),
                        "a block removal must be recorded with the block: target prefix"));
    }

    @Test
    void removeBlockDropKeepsDifferentItem() {
        lootService.setBlockDrop(STONE, COBBLESTONE, 0, null);

        lootService.removeBlockDrop(STONE, DIAMOND);

        Assertions.assertTrue(lootService.getPendingBlockDrops().containsKey(STONE),
                "removing another item must keep the block override");
    }

    @Test
    void clearMobDropsRemovesEveryPendingDropAndSuppressesRuntimeDrops() {
        lootService.addMobDrop(ZOMBIE, DIAMOND, 0.1, 1, 1, 0);
        lootService.addMobDrop(ZOMBIE, DIRT, 0.2, 1, 1, 0);

        lootService.clearMobDrops(ZOMBIE);

        Assertions.assertAll("clearMobDrops must clear pending entries and record a runtime wildcard",
                () -> Assertions.assertTrue(lootService.getPendingMobDrops().get(ZOMBIE) == null
                                || lootService.getPendingMobDrops().get(ZOMBIE).isEmpty(),
                        "clearMobDrops must remove every pending drop of the mob"),
                () -> Assertions.assertEquals(new LootServiceImpl.RemovalEntry("mob:" + ZOMBIE,
                                ILootService.WILDCARD_ITEM),
                        lootService.getPendingRemovals().get(0),
                        "clearMobDrops must record a wildcard removal for runtime drops"));
    }

    @Test
    void clearBlockDropsRemovesPendingOverrideAndRecordsWildcard() {
        lootService.setBlockDrop(STONE, COBBLESTONE, 0, null);

        lootService.clearBlockDrops(STONE);

        Assertions.assertAll("clearBlockDrops must clear the override and record a wildcard removal",
                () -> Assertions.assertFalse(lootService.getPendingBlockDrops().containsKey(STONE),
                        "clearBlockDrops must remove the pending block drop override"),
                () -> Assertions.assertEquals(List.of(new LootServiceImpl.RemovalEntry("block:" + STONE,
                                ILootService.WILDCARD_ITEM)),
                        lootService.getPendingRemovals(),
                        "clearBlockDrops must record a wildcard block removal"));
    }

    @Test
    void clearMethodsRejectBlankIds() {
        Assertions.assertAll("clear methods must reject blank ids",
                () -> Assertions.assertThrows(IllegalArgumentException.class, () -> lootService.clearMobDrops(" "),
                        "a blank mob id must be rejected"),
                () -> Assertions.assertThrows(IllegalArgumentException.class, () -> lootService.clearBlockDrops(""),
                        "a blank block id must be rejected"));
    }
}

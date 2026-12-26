package com.luatweaker.common.loot;

import com.luatweaker.content.DatapackServiceImpl;
import com.luatweaker.loot.LootServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that explicit block overrides emit datapack JSON while additive mob, chest,
 * and fishing entries leave vanilla loot tables untouched for runtime pool injection.
 */
class MinecraftLootProviderTest {

    private static Map<String, String> appliedFiles(Consumer<LootServiceImpl> setup) {
        LootServiceImpl loot = new LootServiceImpl();
        setup.accept(loot);
        DatapackServiceImpl datapack = new DatapackServiceImpl();
        new MinecraftLootProvider(loot, datapack).applyAll();
        return datapack.getVirtualFiles();
    }

    private static Map<String, String> everyTableFiles() {
        return appliedFiles(loot -> {
            loot.addMobDrop("minecraft:zombie", "minecraft:diamond", 0.1, 1, 1, 0);
            loot.addChestLoot("minecraft:chests/simple_dungeon", "minecraft:diamond", 0.1, 1, 1);
            loot.setBlockDrop("minecraft:stone", "minecraft:cobblestone", 0, null);
            loot.addFishingLoot("minecraft:cod", 0.5, "FISH");
        });
    }

    @Test
    void blockOverrideUsesTheGameNamespace() {
        Map<String, String> files = everyTableFiles();
        assertTrue(files.containsKey("data/minecraft/loot_table/blocks/stone.json"),
                "block drop override must be emitted under data/minecraft: " + files.keySet());
    }

    @Test
    void mobLootDoesNotOverwriteVanillaTable() {
        Map<String, String> files = everyTableFiles();
        assertFalse(files.containsKey("data/minecraft/loot_table/entities/zombie.json"),
                "additive mob loot must not overwrite the vanilla entity table: " + files.keySet());
    }

    @Test
    void chestLootDoesNotOverwriteVanillaTable() {
        Map<String, String> files = everyTableFiles();
        assertFalse(files.containsKey("data/minecraft/loot_table/chests/simple_dungeon.json"),
                "additive chest loot must not overwrite the vanilla chest table: " + files.keySet());
    }

    @Test
    void fishingLootDoesNotOverwriteVanillaSubtable() {
        Map<String, String> files = everyTableFiles();
        assertFalse(files.containsKey("data/minecraft/loot_table/gameplay/fishing/fish.json"),
                "additive fishing loot must not overwrite vanilla fishing subtables: " + files.keySet());
    }

    @Test
    void blockOverrideKeepsANonDefaultNamespace() {
        Map<String, String> files = appliedFiles(loot ->
                loot.setBlockDrop("examplemod:crystal_ore", "examplemod:shard", 0, null));

        assertTrue(files.containsKey("data/examplemod/loot_table/blocks/crystal_ore.json"),
                "a namespaced block override must keep its namespace: " + files.keySet());
    }
}

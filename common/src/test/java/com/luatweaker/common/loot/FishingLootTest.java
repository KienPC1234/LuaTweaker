package com.luatweaker.common.loot;

import com.luatweaker.content.DatapackServiceImpl;
import com.luatweaker.loot.LootServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing loot is now injected additively without overwriting vanilla subtables. */
class FishingLootTest {

    private static final String MC = "minecraft";

    @Test
    void fishingLootLeavesDatapackSubtablesUntouched() {
        LootServiceImpl loot = new LootServiceImpl();
        loot.addFishingLoot("minecraft:cod", 0.5, "FISH");
        loot.addFishingLoot("minecraft:name_tag", 0.05, "TREASURE");

        DatapackServiceImpl datapack = new DatapackServiceImpl();
        new MinecraftLootProvider(loot, datapack).applyAll();
        Map<String, String> files = datapack.getVirtualFiles();

        assertTrue(files.isEmpty(),
                "additive fishing loot must not emit replacement datapack tables: " + files.keySet());
    }

    @Test
    void fishSubtableMapsToFishCategory() {
        assertEquals("FISH", RuntimeLootPoolInjector.resolveFishingCategory(MC, "gameplay/fishing/fish"),
                "vanilla fish subtable must map to FISH category");
    }

    @Test
    void junkSubtableMapsToJunkCategory() {
        assertEquals("JUNK", RuntimeLootPoolInjector.resolveFishingCategory(MC, "gameplay/fishing/junk"),
                "vanilla junk subtable must map to JUNK category");
    }

    @Test
    void treasureSubtableMapsToTreasureCategory() {
        assertEquals("TREASURE", RuntimeLootPoolInjector.resolveFishingCategory(MC, "gameplay/fishing/treasure"),
                "vanilla treasure subtable must map to TREASURE category");
    }

    @Test
    void fishingRootRouterIsNotInjectedDirectly() {
        assertNull(RuntimeLootPoolInjector.resolveFishingCategory(MC, "gameplay/fishing"),
                "fishing root router must not match category pool injection");
    }
}

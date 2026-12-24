package com.luatweaker.common.worldgen;

import com.luatweaker.worldgen.WorldgenServiceImpl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Provider and Fabric applier must derive identical datapack feature ids. */
class WorldgenFeatureIdsTest {

    @Test
    void oreAndVegetationIdsUseTheDocumentedPattern() {
        WorldgenServiceImpl.OreEntry ore = new WorldgenServiceImpl.OreEntry(
                "mymod:ruby_ore", "minecraft:overworld", -64, 32, 8, 10, List.of());
        WorldgenServiceImpl.VegetationEntry veg = new WorldgenServiceImpl.VegetationEntry(
                "mymod:crystal_flower", 0.1, List.of("minecraft:plains"), "flower");

        Assertions.assertAll("feature ids must match the datapack file naming contract",
                () -> Assertions.assertEquals("mymod_ruby_ore_ore_0", WorldgenFeatureIds.ore(ore, 0),
                        "ore ids replace the namespace colon and append the registration index"),
                () -> Assertions.assertEquals("mymod_ruby_ore_ore_2", WorldgenFeatureIds.ore(ore, 2),
                        "ore ids must keep the registration index"),
                () -> Assertions.assertEquals("mymod_crystal_flower_veg_1",
                        WorldgenFeatureIds.vegetationBase(veg, 1),
                        "vegetation base ids replace the namespace colon and append the index"));
    }
}

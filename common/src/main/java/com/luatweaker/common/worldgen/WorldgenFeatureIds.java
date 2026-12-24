package com.luatweaker.common.worldgen;

import com.luatweaker.worldgen.WorldgenServiceImpl;
import org.jetbrains.annotations.NotNull;

/** Shared deterministic feature-id naming for the datapack provider and Fabric applier. */
final class WorldgenFeatureIds {

    private WorldgenFeatureIds() {
    }

    static @NotNull String ore(@NotNull WorldgenServiceImpl.OreEntry ore, int index) {
        return ore.blockId().replace(":", "_") + "_ore_" + index;
    }

    static @NotNull String vegetationBase(@NotNull WorldgenServiceImpl.VegetationEntry veg, int index) {
        return veg.blockId().replace(":", "_") + "_veg_" + index;
    }
}

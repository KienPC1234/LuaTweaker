package com.luatweaker.fabric.loot;

import com.luatweaker.common.loot.RuntimeLootPoolInjector;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.world.level.storage.loot.LootPool;

import java.util.List;

/**
 * Injects Lua-registered additive loot pools on Fabric via {@link LootTableEvents#MODIFY},
 * preserving vanilla and modded loot table entries.
 */
public final class FabricLootTableInjector {

    private FabricLootTableInjector() {
    }

    public static void register() {
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            List<LootPool.Builder> pools = RuntimeLootPoolInjector.buildPoolsForTable(key.location(), registries);
            for (LootPool.Builder pool : pools) {
                tableBuilder.withPool(pool);
            }
        });
    }
}

package com.luatweaker.neoforge.loot;

import com.luatweaker.common.loot.RuntimeLootPoolInjector;
import com.luatweaker.common.loot.RuntimeLootRemovalMatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.loot.LootPool;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import java.util.List;

/**
 * Runtime loot-injection and loot-removal interceptor for NeoForge, delegating pool
 * construction to {@link RuntimeLootPoolInjector} and matching rules to
 * {@link RuntimeLootRemovalMatcher}. Loot-table load events stay loader-specific because
 * Architectury's {@code LootEvent} does not expose the {@code HolderLookup.Provider}
 * required to build the looting bonus function.
 */
public final class NeoForgeRuntimeLootHandler {

    private NeoForgeRuntimeLootHandler() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LootTableLoadEvent.class,
                NeoForgeRuntimeLootHandler::onLootTableLoad);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingDropsEvent.class,
                NeoForgeRuntimeLootHandler::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, BlockDropsEvent.class,
                NeoForgeRuntimeLootHandler::onBlockDrops);
    }

    private static void onLootTableLoad(LootTableLoadEvent event) {
        List<LootPool.Builder> pools = RuntimeLootPoolInjector.buildPoolsForTable(
                event.getName(), event.getRegistries());
        for (LootPool.Builder pool : pools) {
            event.getTable().addPool(pool.build());
        }
    }

    private static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        ResourceLocation entityKey = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (entityKey != null) {
            RuntimeLootRemovalMatcher.removeMatchingDrops(
                    event.getDrops(), RuntimeLootRemovalMatcher.MOB_TARGET_PREFIX + entityKey);
        }
    }

    private static void onBlockDrops(BlockDropsEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        ResourceLocation blockKey = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        if (blockKey != null) {
            RuntimeLootRemovalMatcher.removeMatchingDrops(
                    event.getDrops(), RuntimeLootRemovalMatcher.BLOCK_TARGET_PREFIX + blockKey);
        }
    }
}

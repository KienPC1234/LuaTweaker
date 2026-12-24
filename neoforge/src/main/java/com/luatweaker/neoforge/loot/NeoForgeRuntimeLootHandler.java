package com.luatweaker.neoforge.loot;

import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.loot.LootServiceImpl;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

/**
 * Runtime loot-removal interceptor.
 *
 * <p>Lua-added drops (chance, count ranges, Looting, Fortune and Silk Touch) are already
 * emitted into the virtual datapack loot tables by {@code MinecraftLootProvider}; adding
 * them again here duplicated every mob drop and dropped Fortune/Silk Touch support. This
 * handler only strips items that a script explicitly removed via
 * {@code Loot:RemoveMobDrop}/{@code Loot:RemoveBlockDrop}.</p>
 */
public final class NeoForgeRuntimeLootHandler {

    private static final String MOB_TARGET_PREFIX = "mob:";
    private static final String BLOCK_TARGET_PREFIX = "block:";

    private NeoForgeRuntimeLootHandler() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingDropsEvent.class, NeoForgeRuntimeLootHandler::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, BlockDropsEvent.class, NeoForgeRuntimeLootHandler::onBlockDrops);
    }

    private static @Nullable LootServiceImpl resolveLootService() {
        Object serviceObj = LuaServiceRegistry.get("LootServiceImpl");
        return serviceObj instanceof LootServiceImpl lootService ? lootService : null;
    }

    private static void onLivingDrops(LivingDropsEvent event) {
        LootServiceImpl lootService = resolveLootService();
        if (lootService == null) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        String entityId = entityId(entity);
        if (entityId == null) {
            return;
        }
        Collection<ItemEntity> drops = event.getDrops();
        removeMatchingDrops(drops, MOB_TARGET_PREFIX + entityId, lootService.getPendingRemovals());
    }

    private static @Nullable String entityId(@NotNull LivingEntity entity) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key == null ? null : key.toString();
    }

    private static void onBlockDrops(BlockDropsEvent event) {
        LootServiceImpl lootService = resolveLootService();
        if (lootService == null) {
            return;
        }
        if (event.getLevel().isClientSide()) {
            return;
        }
        ResourceLocation blockKey = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        if (blockKey == null) {
            return;
        }
        List<ItemEntity> drops = event.getDrops();
        removeMatchingDrops(drops, BLOCK_TARGET_PREFIX + blockKey, lootService.getPendingRemovals());
    }

    /**
     * Removes every already-dropped item that a {@code Loot:RemoveMobDrop}/{@code Loot:RemoveBlockDrop}
     * registration targets.
     */
    private static void removeMatchingDrops(@NotNull Collection<ItemEntity> drops, @NotNull String targetId,
                                            @NotNull List<LootServiceImpl.RemovalEntry> removals) {
        if (removals.isEmpty()) {
            return;
        }
        drops.removeIf(itemEntity -> matchesRemoval(itemEntity, targetId, removals));
    }

    private static boolean matchesRemoval(@NotNull ItemEntity itemEntity, @NotNull String targetId,
                                          @NotNull List<LootServiceImpl.RemovalEntry> removals) {
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(itemEntity.getItem().getItem());
        if (itemKey == null) {
            return false;
        }
        String itemId = itemKey.toString();
        return removals.stream()
                .anyMatch(removal -> removal.targetId().equals(targetId)
                        && (com.luatweaker.api.loot.ILootService.WILDCARD_ITEM.equals(removal.itemId())
                                || removal.itemId().equals(itemId)));
    }
}

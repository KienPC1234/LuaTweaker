package com.luatweaker.common.loot;

import com.luatweaker.api.loot.ILootService;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.loot.LootServiceImpl;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Shared runtime loot-removal matching for both NeoForge event handlers and Fabric mixins.
 */
public final class RuntimeLootRemovalMatcher {

    public static final String MOB_TARGET_PREFIX = "mob:";
    public static final String BLOCK_TARGET_PREFIX = "block:";

    private RuntimeLootRemovalMatcher() {
    }

    @Nullable
    public static LootServiceImpl resolveLootService() {
        Object serviceObj = LuaServiceRegistry.get("LootServiceImpl");
        return serviceObj instanceof LootServiceImpl lootService ? lootService : null;
    }

    /**
     * Pure matching helper: returns {@code true} when {@code itemId} on {@code targetId}
     * matches any removal entry (exact id or {@link ILootService#WILDCARD_ITEM}).
     */
    public static boolean matchesRemoval(@NotNull String targetId,
                                         @NotNull String itemId,
                                         @NotNull List<LootServiceImpl.RemovalEntry> removals) {
        String normalizedTarget = normalizeTargetId(targetId);
        String normalizedItem = LootServiceImpl.normalizeId(itemId);
        for (LootServiceImpl.RemovalEntry removal : removals) {
            if (!normalizeTargetId(removal.targetId()).equals(normalizedTarget)) {
                continue;
            }
            String removedItem = LootServiceImpl.normalizeId(removal.itemId());
            if (ILootService.WILDCARD_ITEM.equals(removedItem) || removedItem.equals(normalizedItem)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeTargetId(@NotNull String targetId) {
        if (targetId.startsWith(MOB_TARGET_PREFIX)) {
            return MOB_TARGET_PREFIX + LootServiceImpl.normalizeId(targetId.substring(MOB_TARGET_PREFIX.length()));
        }
        if (targetId.startsWith(BLOCK_TARGET_PREFIX)) {
            return BLOCK_TARGET_PREFIX
                    + LootServiceImpl.normalizeId(targetId.substring(BLOCK_TARGET_PREFIX.length()));
        }
        return LootServiceImpl.normalizeId(targetId);
    }

    public static boolean shouldRemoveMobDrop(@NotNull LivingEntity entity, @NotNull ItemStack stack) {
        if (stack.isEmpty() || entity.level().isClientSide()) {
            return false;
        }
        LootServiceImpl lootService = resolveLootService();
        if (lootService == null) {
            return false;
        }
        List<LootServiceImpl.RemovalEntry> removals = lootService.getPendingRemovals();
        if (removals.isEmpty()) {
            return false;
        }
        ResourceLocation entityKey = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (entityKey == null || itemKey == null) {
            return false;
        }
        return matchesRemoval(MOB_TARGET_PREFIX + entityKey, itemKey.toString(), removals);
    }

    public static @NotNull List<ItemStack> filterBlockDrops(@NotNull BlockState state,
                                                            @NotNull List<ItemStack> drops) {
        if (drops.isEmpty()) {
            return drops;
        }
        LootServiceImpl lootService = resolveLootService();
        if (lootService == null) {
            return drops;
        }
        List<LootServiceImpl.RemovalEntry> removals = lootService.getPendingRemovals();
        if (removals.isEmpty()) {
            return drops;
        }
        ResourceLocation blockKey = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockKey == null) {
            return drops;
        }
        String targetId = BLOCK_TARGET_PREFIX + blockKey;
        return retainNonRemoved(drops, targetId, removals);
    }

    private static List<ItemStack> retainNonRemoved(List<ItemStack> drops,
                                                    String targetId,
                                                    List<LootServiceImpl.RemovalEntry> removals) {
        List<ItemStack> kept = null;
        for (int i = 0; i < drops.size(); i++) {
            ItemStack stack = drops.get(i);
            ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
            boolean remove = itemKey != null && matchesRemoval(targetId, itemKey.toString(), removals);
            if (remove && kept == null) {
                kept = copyPrefix(drops, i);
            } else if (!remove && kept != null) {
                kept.add(stack);
            }
        }
        return kept != null ? kept : drops;
    }

    private static List<ItemStack> copyPrefix(List<ItemStack> drops, int endExclusive) {
        return new ArrayList<>(drops.subList(0, endExclusive));
    }

    public static void removeMatchingDrops(@NotNull Collection<ItemEntity> drops, @NotNull String targetId) {
        LootServiceImpl lootService = resolveLootService();
        if (lootService == null) {
            return;
        }
        List<LootServiceImpl.RemovalEntry> removals = lootService.getPendingRemovals();
        if (removals.isEmpty()) {
            return;
        }
        drops.removeIf(itemEntity -> {
            ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(itemEntity.getItem().getItem());
            return itemKey != null && matchesRemoval(targetId, itemKey.toString(), removals);
        });
    }
}

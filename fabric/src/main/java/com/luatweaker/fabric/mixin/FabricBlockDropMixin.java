package com.luatweaker.fabric.mixin;

import com.luatweaker.common.loot.RuntimeLootRemovalMatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Objects;

/**
 * Strips block drops targeted by {@code Loot:RemoveBlockDrop} on Fabric.
 */
@Mixin(Block.class)
public final class FabricBlockDropMixin {

    private FabricBlockDropMixin() {
    }

    @Inject(
            method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lnet/minecraft/server/level/ServerLevel;"
                    + "Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/level/block/entity/BlockEntity;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true
    )
    static void filterRemovedBlockDrops(BlockState state,
                                        ServerLevel level,
                                        BlockPos pos,
                                        BlockEntity blockEntity,
                                        CallbackInfoReturnable<List<ItemStack>> cir) {
        filterDrops(state, level, pos, cir);
    }

    @Inject(
            method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lnet/minecraft/server/level/ServerLevel;"
                    + "Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/level/block/entity/BlockEntity;"
                    + "Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true
    )
    static void filterRemovedBlockDropsWithContext(BlockState state,
                                                   ServerLevel level,
                                                   BlockPos pos,
                                                   BlockEntity blockEntity,
                                                   Entity entity,
                                                   ItemStack tool,
                                                   CallbackInfoReturnable<List<ItemStack>> cir) {
        filterDrops(state, level, pos, cir);
    }

    private static void filterDrops(BlockState state,
                                    ServerLevel level,
                                    BlockPos pos,
                                    CallbackInfoReturnable<List<ItemStack>> cir) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(pos, "pos");
        if (level.isClientSide()) {
            return;
        }
        List<ItemStack> original = cir.getReturnValue();
        List<ItemStack> filtered = RuntimeLootRemovalMatcher.filterBlockDrops(state, original);
        if (filtered.size() != original.size()) {
            cir.setReturnValue(filtered);
        }
    }
}

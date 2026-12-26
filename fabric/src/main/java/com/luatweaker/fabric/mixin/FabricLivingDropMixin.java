package com.luatweaker.fabric.mixin;

import com.luatweaker.common.loot.RuntimeLootRemovalMatcher;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

/**
 * Filters mob drops targeted by {@code Loot:RemoveMobDrop} on Fabric.
 */
@Mixin(LivingEntity.class)
public class FabricLivingDropMixin {

    @ModifyArg(
            method = "dropFromLootTable",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems("
                            + "Lnet/minecraft/world/level/storage/loot/LootParams;JLjava/util/function/Consumer;)V"
            ),
            index = 2
    )
    Consumer<ItemStack> filterRemovedMobDrops(Consumer<ItemStack> original) {
        LivingEntity self = (LivingEntity) (Object) this;
        return stack -> {
            if (!RuntimeLootRemovalMatcher.shouldRemoveMobDrop(self, stack)) {
                original.accept(stack);
            }
        };
    }
}

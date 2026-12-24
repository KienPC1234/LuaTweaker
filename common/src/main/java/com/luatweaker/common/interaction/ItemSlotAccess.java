package com.luatweaker.common.interaction;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Shared slot reads/writes for player inventories, containers and direct item stacks. */
final class ItemSlotAccess {

    private ItemSlotAccess() {
    }

    static ItemStack stack(@Nullable Object owner, int slot, @Nullable ItemStack directStack) {
        if (owner instanceof Container container && validContainerSlot(container, slot)) {
            return container.getItem(slot);
        }
        if (owner instanceof Player player && validPlayerSlot(player, slot)) {
            return player.getInventory().getItem(slot);
        }
        return directStack != null ? directStack : ItemStack.EMPTY;
    }

    static void setCount(@Nullable Object owner, int slot, ItemStack stack, int count) {
        if (stack.isEmpty()) {
            return;
        }
        if (count <= 0) {
            clearSlot(owner, slot, stack);
            return;
        }
        stack.setCount(count);
        markChanged(owner, slot);
    }

    private static void clearSlot(@Nullable Object owner, int slot, ItemStack stack) {
        if (owner instanceof Container container && validContainerSlot(container, slot)) {
            container.setItem(slot, ItemStack.EMPTY);
            container.setChanged();
            return;
        }
        if (owner instanceof Player player && validPlayerSlot(player, slot)) {
            player.getInventory().setItem(slot, ItemStack.EMPTY);
            return;
        }
        stack.setCount(0);
    }

    static void markChanged(@Nullable Object owner, int slot) {
        if (owner instanceof Container container && validContainerSlot(container, slot)) {
            container.setChanged();
        }
    }

    static boolean drop(@Nullable Object owner, int slot, @Nullable ItemStack directStack,
                        Object actorEntity, int count) {
        if (owner instanceof Container container && actorEntity instanceof Player player) {
            return dropFromContainer(container, slot, player, count);
        }
        return owner instanceof Player player && dropFromPlayer(player, slot, directStack, count);
    }

    private static boolean dropFromContainer(Container container, int slot, Player player, int count) {
        if (!validContainerSlot(container, slot)) {
            return false;
        }
        ItemStack stack = container.getItem(slot);
        if (stack.isEmpty()) {
            return false;
        }
        ItemStack dropStack = container.removeItem(slot, Math.min(count, stack.getCount()));
        if (dropStack.isEmpty()) {
            return false;
        }
        container.setChanged();
        player.drop(dropStack, false);
        return true;
    }

    private static boolean dropFromPlayer(Player player, int slot, @Nullable ItemStack directStack, int count) {
        ItemStack stack = validPlayerSlot(player, slot) ? player.getInventory().getItem(slot) : directStack;
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ItemStack dropStack = stack.split(Math.min(count, stack.getCount()));
        player.drop(dropStack, false);
        return true;
    }

    private static boolean validContainerSlot(Container container, int slot) {
        return slot >= 0 && slot < container.getContainerSize();
    }

    private static boolean validPlayerSlot(Player player, int slot) {
        return slot >= 0 && slot < player.getInventory().getContainerSize();
    }
}

package com.luatweaker.fabric.capability;

import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Verified, optionally simulated slot writes for vanilla {@link Container}s. */
final class FabricSlotWrite {

    private FabricSlotWrite() {
    }

    static int insertAtSlot(Container container, int slot, Item item, int count,
                            @Nullable Direction side, boolean simulate) {
        if (slot < 0 || slot >= container.getContainerSize() || count <= 0) {
            return 0;
        }
        ItemStack template = new ItemStack(item);
        if (!FabricContainerItems.canPlaceThroughFace(container, slot, template, side)
                || !container.canPlaceItem(slot, template)) {
            return 0;
        }
        ItemStack inSlot = container.getItem(slot);
        if (inSlot.isEmpty()) {
            return insertIntoEmpty(container, slot, template, count, simulate);
        }
        if (canStackInto(container, slot, inSlot, item)) {
            return stackIntoExisting(container, inSlot, count, simulate);
        }
        return 0;
    }

    private static int insertIntoEmpty(Container container, int slot, ItemStack template,
                                       int count, boolean simulate) {
        int limit = Math.min(template.getMaxStackSize(), container.getMaxStackSize());
        int toAdd = Math.min(count, limit);
        if (simulate) {
            return toAdd;
        }
        container.setItem(slot, template.copyWithCount(toAdd));
        // Verify the container actually accepted the stack (locked/filtered slots silently
        // reject setItem); never report an item as inserted when it vanished.
        int added = Math.min(toAdd, container.getItem(slot).getCount());
        if (added > 0) {
            container.setChanged();
        }
        return added;
    }

    private static int stackIntoExisting(Container container, ItemStack inSlot,
                                         int count, boolean simulate) {
        int space = inSlot.getMaxStackSize() - inSlot.getCount();
        int toAdd = Math.min(count, space);
        if (simulate) {
            return toAdd;
        }
        int before = inSlot.getCount();
        inSlot.grow(toAdd);
        int added = inSlot.getCount() - before;
        if (added > 0) {
            container.setChanged();
        }
        return added;
    }

    private static boolean canStackInto(Container container, int slot, ItemStack inSlot, Item item) {
        return inSlot.is(item) && inSlot.getCount() < inSlot.getMaxStackSize()
                && container.canPlaceItem(slot, inSlot);
    }
}

package com.luatweaker.fabric.capability;

import com.luatweaker.common.container.CustomContainerBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Vanilla/Lua container item slots, insertion and extraction (side rules, locks, filters). */
final class FabricContainerItems {

    private FabricContainerItems() {
    }

    static List<Map<String, Object>> slots(Container container, @Nullable Direction side) {
        List<Map<String, Object>> slots = new ArrayList<>();
        for (int i : accessibleSlots(container, side)) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) {
                slots.add(slotResult(i, stack));
            }
        }
        return slots;
    }

    static int insert(Container container, int slot, Item item, int count,
                      @Nullable Direction side, boolean simulate) {
        if (slot >= 0) {
            return FabricSlotWrite.insertAtSlot(container, slot, item, count, side, simulate);
        }
        int remaining = count;
        int requested = count;
        for (int i : accessibleSlots(container, side)) {
            if (remaining <= 0) {
                break;
            }
            remaining -= FabricSlotWrite.insertAtSlot(container, i, item, remaining, side, simulate);
        }
        return requested - remaining;
    }

    static int insertCustom(CustomContainerBlockEntity custom, int slot, Item item, int count,
                            @Nullable Direction side, boolean simulate) {
        if (slot >= 0) {
            return insertCustomSlot(custom, slot, item, count, side, simulate);
        }
        int remaining = count;
        int requested = count;
        for (int i = 0; i < custom.getSlots() && remaining > 0; i++) {
            remaining -= insertCustomSlot(custom, i, item, remaining, side, simulate);
        }
        return requested - remaining;
    }

    private static int insertCustomSlot(CustomContainerBlockEntity custom, int slot, Item item,
                                        int count, @Nullable Direction side, boolean simulate) {
        if (slot < 0 || slot >= custom.getSlots() || count <= 0) {
            return 0;
        }
        ItemStack stack = new ItemStack(item, count);
        if (!canPlaceThroughFace(custom, slot, stack, side)) {
            return 0;
        }
        int requested = stack.getCount();
        ItemStack remainder = custom.insertItem(slot, stack, simulate);
        return requested - remainder.getCount();
    }

    @Nullable
    static Map<String, Object> extract(Container container, int slot, int count,
                                       @Nullable Direction side, boolean simulate) {
        if (slot < 0 || slot >= container.getContainerSize()) {
            return null;
        }
        ItemStack inSlot = container.getItem(slot);
        if (inSlot.isEmpty() || !canTakeThroughFace(container, slot, inSlot, side)) {
            return null;
        }
        int toTake = Math.min(count, inSlot.getCount());
        if (simulate) {
            return slotResult(slot, inSlot.copyWithCount(toTake));
        }
        ItemStack removed = container.removeItem(slot, toTake);
        if (removed.isEmpty()) {
            return null;
        }
        container.setChanged();
        return slotResult(slot, removed);
    }

    @Nullable
    static Map<String, Object> extractCustom(CustomContainerBlockEntity custom, int slot, int count,
                                             @Nullable Direction side, boolean simulate) {
        if (slot < 0 || slot >= custom.getSlots()) {
            return null;
        }
        ItemStack inSlot = custom.getItem(slot);
        if (inSlot.isEmpty() || !canTakeThroughFace(custom, slot, inSlot, side)) {
            return null;
        }
        ItemStack removed = custom.extractItem(slot, count, simulate);
        return removed.isEmpty() ? null : slotResult(slot, removed);
    }

    static int[] accessibleSlots(Container container, @Nullable Direction side) {
        if (container instanceof WorldlyContainer worldly && side != null) {
            return worldly.getSlotsForFace(side);
        }
        int[] all = new int[container.getContainerSize()];
        for (int i = 0; i < all.length; i++) {
            all[i] = i;
        }
        return all;
    }

    static boolean canPlaceThroughFace(Container container, int slot, ItemStack stack,
                                       @Nullable Direction side) {
        if (container instanceof WorldlyContainer worldly && side != null) {
            return worldly.canPlaceItemThroughFace(slot, stack, side);
        }
        return true;
    }

    private static boolean canTakeThroughFace(Container container, int slot, ItemStack stack,
                                              @Nullable Direction side) {
        if (container instanceof WorldlyContainer worldly && side != null) {
            return worldly.canTakeItemThroughFace(slot, stack, side);
        }
        return true;
    }

    private static Map<String, Object> slotResult(int slot, ItemStack stack) {
        return Map.of(
                "Slot", slot,
                "Id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                "Count", stack.getCount());
    }
}

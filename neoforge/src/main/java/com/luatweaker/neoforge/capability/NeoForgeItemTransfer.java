package com.luatweaker.neoforge.capability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** Slot-aware item capability helpers for {@link NeoForgeTransferCapability}. */
final class NeoForgeItemTransfer {

    private NeoForgeItemTransfer() {
    }

    static int insert(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                      int slot, Item item, int count, boolean simulate) {
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, dir);
        if (handler == null || count <= 0) {
            return 0;
        }
        ItemStack remaining = new ItemStack(item, count);
        int requested = remaining.getCount();
        if (slot >= 0) {
            if (slot >= handler.getSlots()) {
                return 0;
            }
            remaining = handler.insertItem(slot, remaining, simulate);
            return requested - remaining.getCount();
        }
        for (int index = 0; index < handler.getSlots() && !remaining.isEmpty(); index++) {
            remaining = handler.insertItem(index, remaining, simulate);
        }
        return requested - remaining.getCount();
    }

    @Nullable
    static Map<String, Object> extract(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                                       int slot, int count, boolean simulate) {
        if (slot < 0 || count <= 0) {
            return null;
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, dir);
        if (handler == null || slot >= handler.getSlots()) {
            return null;
        }
        ItemStack taken = handler.extractItem(slot, count, simulate);
        if (taken.isEmpty()) {
            return null;
        }
        return Map.of(
                "Slot", slot,
                "Id", BuiltInRegistries.ITEM.getKey(taken.getItem()).toString(),
                "Count", taken.getCount());
    }
}

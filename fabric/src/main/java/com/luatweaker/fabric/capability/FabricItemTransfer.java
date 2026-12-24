package com.luatweaker.fabric.capability;

import com.luatweaker.common.container.CustomContainerBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/** Entry point for Fabric item transfer across vanilla, Lua and Fabric-API handlers. */
final class FabricItemTransfer {

    private FabricItemTransfer() {
    }

    @Nullable
    static List<Map<String, Object>> slots(ServerLevel level, BlockPos pos, @Nullable Direction dir) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof Container container) {
            return container.getContainerSize() > 0 ? FabricContainerItems.slots(container, dir) : null;
        }
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, dir);
        return storage == null ? null : FabricCapabilitySupport.collectStorageSlots(storage);
    }

    static int insert(ServerLevel level, BlockPos pos, @Nullable Direction dir, Item item, int count) {
        return insertAtSlot(level, pos, dir, -1, item, count, false);
    }

    static int insertAtSlot(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                            int slot, Item item, int count, boolean simulate) {
        if (count <= 0) {
            return 0;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CustomContainerBlockEntity custom) {
            return FabricContainerItems.insertCustom(custom, slot, item, count, dir, simulate);
        }
        if (be instanceof Container container) {
            return container.getContainerSize() > 0
                    ? FabricContainerItems.insert(container, slot, item, count, dir, simulate) : 0;
        }
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, dir);
        return storage == null ? 0
                : FabricCapabilitySupport.insertIntoStorage(storage, item, count, simulate);
    }

    @Nullable
    static Map<String, Object> extract(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                                       int slot, int count) {
        return extractFrom(level, pos, dir, slot, count, false);
    }

    @Nullable
    static Map<String, Object> simulateExtract(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                                               int slot, int count) {
        return extractFrom(level, pos, dir, slot, count, true);
    }

    @Nullable
    private static Map<String, Object> extractFrom(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                                                   int slot, int count, boolean simulate) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CustomContainerBlockEntity custom) {
            return FabricContainerItems.extractCustom(custom, slot, count, dir, simulate);
        }
        if (be instanceof Container container) {
            return FabricContainerItems.extract(container, slot, count, dir, simulate);
        }
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, dir);
        return storage == null ? null : FabricCapabilitySupport.extractFromStorage(storage, slot, count, simulate);
    }
}

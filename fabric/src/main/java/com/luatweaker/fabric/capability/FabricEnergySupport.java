package com.luatweaker.fabric.capability;

import com.luatweaker.common.container.CustomContainerBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.Map;

/** Energy lookup/mutation helpers shared by {@link FabricCapabilityPlatform} and transfers. */
final class FabricEnergySupport {

    private FabricEnergySupport() {
    }

    @Nullable
    static Map<String, Object> get(ServerLevel level, BlockPos pos, @Nullable Direction dir) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CustomContainerBlockEntity custom && custom.getEnergyCapacity() > 0) {
            return Map.<String, Object>of(
                    "Stored", custom.getEnergyStored(),
                    "Max", custom.getMaxEnergyStored(),
                    "CanExtract", custom.canExtract(),
                    "CanReceive", custom.canReceive());
        }
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, dir);
        if (storage == null) {
            return null;
        }
        return Map.<String, Object>of(
                "Stored", clamp(storage.getAmount()),
                "Max", clamp(storage.getCapacity()),
                "CanExtract", storage.supportsExtraction(),
                "CanReceive", storage.supportsInsertion());
    }

    static int insert(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                      int amount, boolean simulate) {
        if (amount <= 0) {
            return 0;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CustomContainerBlockEntity custom && custom.getEnergyCapacity() > 0) {
            return custom.receiveEnergy(amount, simulate);
        }
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, dir);
        if (storage == null) {
            return 0;
        }
        try (Transaction tx = Transaction.openOuter()) {
            long inserted = storage.insert(amount, tx);
            if (!simulate) {
                tx.commit();
            }
            return clamp(inserted);
        }
    }

    static int extract(ServerLevel level, BlockPos pos, @Nullable Direction dir,
                       int amount, boolean simulate) {
        if (amount <= 0) {
            return 0;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CustomContainerBlockEntity custom && custom.getEnergyCapacity() > 0) {
            return custom.extractEnergy(amount, simulate);
        }
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, dir);
        if (storage == null) {
            return 0;
        }
        try (Transaction tx = Transaction.openOuter()) {
            long extracted = storage.extract(amount, tx);
            if (!simulate) {
                tx.commit();
            }
            return clamp(extracted);
        }
    }

    private static int clamp(long value) {
        return (int) Math.max(0L, Math.min(value, Integer.MAX_VALUE));
    }
}

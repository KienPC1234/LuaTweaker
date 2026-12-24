package com.luatweaker.fabric.capability;

import com.luatweaker.common.container.CustomContainerBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import org.jetbrains.annotations.NotNull;
import team.reborn.energy.api.EnergyStorage;

/**
 * Team Reborn Energy adapter for {@link CustomContainerBlockEntity}. Energy values are
 * already long-friendly ints, so the transaction snapshot just stores the stored amount.
 */
public final class FabricEnergyStorage extends SnapshotParticipant<Integer> implements EnergyStorage {

    private final CustomContainerBlockEntity blockEntity;

    public FabricEnergyStorage(@NotNull CustomContainerBlockEntity blockEntity) {
        super();
        this.blockEntity = blockEntity;
    }

    @Override
    public boolean supportsInsertion() {
        return blockEntity.canReceive();
    }

    @Override
    public long insert(long maxAmount, TransactionContext transaction) {
        if (maxAmount <= 0) {
            return 0;
        }
        int requested = (int) Math.min(maxAmount, Integer.MAX_VALUE);
        int simulated = blockEntity.receiveEnergy(requested, true);
        if (simulated <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        return blockEntity.receiveEnergy(simulated, false);
    }

    @Override
    public boolean supportsExtraction() {
        return blockEntity.canExtract();
    }

    @Override
    public long extract(long maxAmount, TransactionContext transaction) {
        if (maxAmount <= 0) {
            return 0;
        }
        int requested = (int) Math.min(maxAmount, Integer.MAX_VALUE);
        int simulated = blockEntity.extractEnergy(requested, true);
        if (simulated <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        return blockEntity.extractEnergy(simulated, false);
    }

    @Override
    public long getAmount() {
        return blockEntity.getEnergyStored();
    }

    @Override
    public long getCapacity() {
        return blockEntity.getMaxEnergyStored();
    }

    @Override
    protected Integer createSnapshot() {
        return blockEntity.getEnergyStored();
    }

    @Override
    protected void readSnapshot(Integer snapshot) {
        blockEntity.setEnergyStored(snapshot == null ? 0 : snapshot);
    }
}

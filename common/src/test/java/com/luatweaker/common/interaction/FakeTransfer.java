package com.luatweaker.common.interaction;

import com.luatweaker.api.pal.IPlatformTransfer;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Dry-run/slot-aware transfer double paired with {@link FakeCapability}. */
final class FakeTransfer implements IPlatformTransfer {

    private final FakeCapability capability;

    FakeTransfer(FakeCapability capability) {
        this.capability = capability;
    }

    private FakeCapability.FakeNode node(int x) {
        return x == 2 ? capability.destination : capability.source;
    }

    @Override
    public int simulateInsertEnergy(String dimension, int x, int y, int z, int amount, String side) {
        FakeCapability.FakeNode n = node(x);
        return Math.max(0, Math.min(amount, Math.min(n.maxReceive, n.capacity - n.stored)));
    }

    @Override
    public int simulateExtractEnergy(String dimension, int x, int y, int z, int amount, String side) {
        FakeCapability.FakeNode n = node(x);
        return Math.max(0, Math.min(amount, Math.min(n.maxExtract, n.stored)));
    }

    @Override
    public int simulateFillFluid(String dimension, int x, int y, int z,
                                 String fluidId, int amount, String side) {
        FakeCapability.FakeNode n = node(x);
        if (!n.fluidId.equals(fluidId)) {
            return 0;
        }
        return Math.max(0, Math.min(amount, n.fluidCapacity - n.fluidAmount));
    }

    @Override
    public int simulateDrainFluid(String dimension, int x, int y, int z,
                                  String fluidId, int amount, String side) {
        FakeCapability.FakeNode n = node(x);
        if (fluidId != null && !fluidId.isEmpty() && !n.fluidId.equals(fluidId)) {
            return 0;
        }
        return Math.max(0, Math.min(amount, n.fluidAmount));
    }

    @Override
    public int insertItemAtSlot(String dimension, int x, int y, int z, int slot,
                                String itemId, int count, String side, boolean simulate) {
        FakeCapability.FakeNode n = node(x);
        int accepted = Math.max(0, Math.min(count, n.itemCapacity - n.itemCount));
        if (!simulate) {
            n.itemCount += accepted;
        }
        return accepted;
    }

    @Override
    public @Nullable Map<String, Object> simulateExtractItem(String dimension, int x, int y, int z,
                                                             int slot, int count, String side) {
        FakeCapability.FakeNode n = node(x);
        if (slot != 0 || n.itemCount <= 0) {
            return Map.of();
        }
        Map<String, Object> data = new ConcurrentHashMap<>();
        data.put("Slot", 0);
        data.put("Id", "minecraft:stone");
        data.put("Count", Math.min(count, n.itemCount));
        return data;
    }
}

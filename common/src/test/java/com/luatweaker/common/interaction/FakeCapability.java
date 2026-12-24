package com.luatweaker.common.interaction;

import com.luatweaker.api.pal.IPlatformCapability;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Two-node capability double (x=1 source, x=2 destination) for transfer tests. */
final class FakeCapability implements IPlatformCapability {

    static final class FakeNode {
        int stored = 100;
        int capacity = 400;
        int maxReceive = 1000;
        int maxExtract = 1000;
        int itemCount;
        int itemCapacity = 64;
        String fluidId = "minecraft:water";
        int fluidAmount = 100;
        int fluidCapacity = 400;
    }

    final FakeNode source = new FakeNode();
    final FakeNode destination = new FakeNode();

    private FakeNode node(int x) {
        return x == 2 ? destination : source;
    }

    @Override
    public Map<String, Object> getEnergy(String dimension, int x, int y, int z, String side) {
        FakeNode n = node(x);
        return Map.<String, Object>of("Stored", n.stored, "Max", n.capacity,
                "CanExtract", true, "CanReceive", true);
    }

    @Override
    public int insertEnergy(String dimension, int x, int y, int z, int amount, String side) {
        FakeNode n = node(x);
        int accepted = Math.max(0, Math.min(amount, Math.min(n.maxReceive, n.capacity - n.stored)));
        n.stored += accepted;
        return accepted;
    }

    @Override
    public int extractEnergy(String dimension, int x, int y, int z, int amount, String side) {
        FakeNode n = node(x);
        int taken = Math.max(0, Math.min(amount, Math.min(n.maxExtract, n.stored)));
        n.stored -= taken;
        return taken;
    }

    @Override
    public List<Map<String, Object>> getItemSlots(String dimension, int x, int y, int z, String side) {
        return List.of();
    }

    @Override
    public int insertItem(String dimension, int x, int y, int z, String itemId, int count, String side) {
        FakeNode n = node(x);
        int accepted = Math.max(0, Math.min(count, n.itemCapacity - n.itemCount));
        n.itemCount += accepted;
        return accepted;
    }

    @Override
    public @Nullable Map<String, Object> extractItem(String dimension, int x, int y, int z,
                                                     int slot, int count, String side) {
        FakeNode n = node(x);
        if (slot != 0 || n.itemCount <= 0) {
            return Map.of();
        }
        int taken = Math.min(count, n.itemCount);
        n.itemCount -= taken;
        Map<String, Object> data = new ConcurrentHashMap<>();
        data.put("Slot", 0);
        data.put("Id", "minecraft:stone");
        data.put("Count", taken);
        return data;
    }

    @Override
    public Map<String, Object> getFluid(String dimension, int x, int y, int z, String side) {
        FakeNode n = node(x);
        return Map.<String, Object>of("Id", n.fluidId, "Amount", n.fluidAmount, "Capacity", n.fluidCapacity);
    }

    @Override
    public int fillFluid(String dimension, int x, int y, int z, String fluidId, int amount, String side) {
        FakeNode n = node(x);
        if (!n.fluidId.equals(fluidId)) {
            return 0;
        }
        int accepted = Math.max(0, Math.min(amount, n.fluidCapacity - n.fluidAmount));
        n.fluidAmount += accepted;
        return accepted;
    }

    @Override
    public int drainFluid(String dimension, int x, int y, int z, String fluidId, int amount, String side) {
        FakeNode n = node(x);
        if (!n.fluidId.equals(fluidId)) {
            return 0;
        }
        int taken = Math.max(0, Math.min(amount, n.fluidAmount));
        n.fluidAmount -= taken;
        return taken;
    }
}

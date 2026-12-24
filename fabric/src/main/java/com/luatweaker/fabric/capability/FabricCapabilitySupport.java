package com.luatweaker.fabric.capability;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Id/side parsing, storage-slot and fluid-storage helpers supporting {@link FabricCapabilityPlatform}. */
final class FabricCapabilitySupport {

    private FabricCapabilitySupport() {
    }

    static List<Map<String, Object>> collectStorageSlots(Storage<ItemVariant> storage) {
        List<Map<String, Object>> slots = new ArrayList<>();
        int slotIdx = 0;
        for (StorageView<ItemVariant> view : storage) {
            if (!view.isResourceBlank() && view.getAmount() > 0) {
                slots.add(Map.of(
                        "Slot", slotIdx,
                        "Id", BuiltInRegistries.ITEM.getKey(view.getResource().getItem()).toString(),
                        "Count", (int) Math.min(view.getAmount(), Integer.MAX_VALUE)
                ));
            }
            slotIdx++;
        }
        return slots;
    }

    static int insertIntoStorage(Storage<ItemVariant> storage, Item item, int count, boolean simulate) {
        try (Transaction tx = Transaction.openOuter()) {
            long inserted = storage.insert(ItemVariant.of(item), count, tx);
            if (!simulate) {
                tx.commit();
            }
            return (int) inserted;
        }
    }

    @Nullable
    static Map<String, Object> extractFromStorage(Storage<ItemVariant> storage, int slot, int count,
                                                  boolean simulate) {
        int index = 0;
        for (StorageView<ItemVariant> view : storage) {
            if (index == slot) {
                if (view.isResourceBlank() || view.getAmount() <= 0) {
                    return null;
                }
                long amount = Math.min(count, view.getAmount());
                try (Transaction tx = Transaction.openOuter()) {
                    long extracted = storage.extract(view.getResource(), amount, tx);
                    if (extracted <= 0) {
                        return null;
                    }
                    if (!simulate) {
                        tx.commit();
                    }
                    return Map.of(
                            "Slot", slot,
                            "Id", BuiltInRegistries.ITEM.getKey(view.getResource().getItem()).toString(),
                            "Count", (int) Math.min(extracted, Integer.MAX_VALUE));
                }
            }
            index++;
        }
        return null;
    }

    @Nullable
    static Direction parseSide(@Nullable String side) {
        if (side == null || side.isBlank()) {
            return null;
        }
        try {
            return Direction.valueOf(side.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    static Item resolveItem(String itemId) {
        ResourceLocation rl = itemId.contains(":")
                ? ResourceLocation.tryParse(itemId)
                : ResourceLocation.fromNamespaceAndPath("minecraft", itemId);
        return rl == null ? null : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
    }

    @Nullable
    static Fluid resolveFluid(@Nullable String fluidId) {
        if (fluidId == null || fluidId.isBlank()) {
            return null;
        }
        String trimmed = fluidId.trim();
        ResourceLocation rl = trimmed.contains(":")
                ? ResourceLocation.tryParse(trimmed)
                : ResourceLocation.fromNamespaceAndPath("minecraft", trimmed);
        if (rl == null) {
            return null;
        }
        Fluid fluid = BuiltInRegistries.FLUID.getOptional(rl).orElse(null);
        return fluid == Fluids.EMPTY ? null : fluid;
    }

    @Nullable
    static Map<String, Object> readFluidStorage(Storage<FluidVariant> storage) {
        Iterator<StorageView<FluidVariant>> iterator = storage.iterator();
        if (!iterator.hasNext()) {
            return null;
        }
        StorageView<FluidVariant> view = iterator.next();
        String fluidId = view.isResourceBlank()
                ? ""
                : BuiltInRegistries.FLUID.getKey(view.getResource().getFluid()).toString();
        int amountMb = (int) Math.min(view.getAmount() / FabricFluidStorage.DROPLETS_PER_MB, Integer.MAX_VALUE);
        int capacityMb = (int) Math.min(view.getCapacity() / FabricFluidStorage.DROPLETS_PER_MB, Integer.MAX_VALUE);
        return Map.of("Id", fluidId, "Amount", amountMb, "Capacity", capacityMb);
    }

    static int insertFluidIntoStorage(Storage<FluidVariant> storage, Fluid fluid, int amountMb,
                                      boolean simulate) {
        long droplets = amountMb * FabricFluidStorage.DROPLETS_PER_MB;
        try (Transaction tx = Transaction.openOuter()) {
            long inserted = storage.insert(FluidVariant.of(fluid), droplets, tx);
            if (!simulate) {
                tx.commit();
            }
            return (int) (inserted / FabricFluidStorage.DROPLETS_PER_MB);
        }
    }

    static int drainFluidFromStorage(Storage<FluidVariant> storage, @Nullable Fluid wanted,
                                     int amountMb, boolean simulate) {
        long droplets = amountMb * FabricFluidStorage.DROPLETS_PER_MB;
        for (StorageView<FluidVariant> view : storage) {
            if (view.isResourceBlank() || view.getAmount() <= 0) {
                continue;
            }
            Fluid current = view.getResource().getFluid();
            if (wanted == null || current.isSame(wanted)) {
                try (Transaction tx = Transaction.openOuter()) {
                    long extracted = storage.extract(view.getResource(), droplets, tx);
                    if (!simulate) {
                        tx.commit();
                    }
                    return (int) (extracted / FabricFluidStorage.DROPLETS_PER_MB);
                }
            }
        }
        return 0;
    }
}

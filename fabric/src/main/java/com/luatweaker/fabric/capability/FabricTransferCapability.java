package com.luatweaker.fabric.capability;

import com.luatweaker.api.pal.IPlatformTransfer;
import com.luatweaker.common.container.CustomContainerBlockEntity;
import com.luatweaker.common.interaction.ServerLevels;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** Fabric dry-run/slot-aware transfer bridge backed by Transfer API transactions. */
public class FabricTransferCapability implements IPlatformTransfer {

    private static final String ANY_FLUID = "*";

    @Override
    public int simulateInsertEnergy(@NotNull String dimension, int x, int y, int z, int amount,
                                    @Nullable String side) {
        if (amount <= 0) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            return ServerLevels.hasLoadedChunk(level, pos)
                    ? FabricEnergySupport.insert(level, pos, FabricCapabilitySupport.parseSide(side), amount, true)
                    : 0;
        });
    }

    @Override
    public int simulateExtractEnergy(@NotNull String dimension, int x, int y, int z, int amount,
                                     @Nullable String side) {
        if (amount <= 0) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            return ServerLevels.hasLoadedChunk(level, pos)
                    ? FabricEnergySupport.extract(level, pos, FabricCapabilitySupport.parseSide(side), amount, true)
                    : 0;
        });
    }

    @Override
    public int simulateFillFluid(@NotNull String dimension, int x, int y, int z,
                                 @NotNull String fluidId, int amount, @Nullable String side) {
        Fluid fluid = FabricCapabilitySupport.resolveFluid(fluidId);
        if (amount <= 0 || fluid == null) {
            return 0;
        }
        String canonical = BuiltInRegistries.FLUID.getKey(fluid).toString();
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof CustomContainerBlockEntity custom && custom.getFluidCapacity() > 0) {
                return custom.fillFluid(canonical, amount, false);
            }
            Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos,
                    FabricCapabilitySupport.parseSide(side));
            return storage == null ? 0
                    : FabricCapabilitySupport.insertFluidIntoStorage(storage, fluid, amount, true);
        });
    }

    @Override
    public int simulateDrainFluid(@NotNull String dimension, int x, int y, int z,
                                  @Nullable String fluidId, int amount, @Nullable String side) {
        if (amount <= 0) {
            return 0;
        }
        boolean anyFluid = fluidId == null || fluidId.isBlank() || ANY_FLUID.equals(fluidId.trim());
        Fluid wanted = anyFluid ? null : FabricCapabilitySupport.resolveFluid(fluidId);
        if (!anyFluid && wanted == null) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof CustomContainerBlockEntity custom && custom.getFluidCapacity() > 0) {
                return FabricCapabilityPlatform.drainCustomFluid(custom, wanted, amount, false);
            }
            Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos,
                    FabricCapabilitySupport.parseSide(side));
            return storage == null ? 0
                    : FabricCapabilitySupport.drainFluidFromStorage(storage, wanted, amount, true);
        });
    }

    @Override
    public int insertItemAtSlot(@NotNull String dimension, int x, int y, int z, int slot,
                                @NotNull String itemId, int count, @Nullable String side, boolean simulate) {
        if (count <= 0) {
            return 0;
        }
        Item item = FabricCapabilitySupport.resolveItem(itemId);
        if (item == null) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            return FabricItemTransfer.insertAtSlot(level, pos, FabricCapabilitySupport.parseSide(side),
                    slot, item, count, simulate);
        });
    }

    @Override
    public @Nullable Map<String, Object> simulateExtractItem(@NotNull String dimension, int x, int y, int z,
                                                             int slot, int count, @Nullable String side) {
        if (count <= 0 || slot < 0) {
            return null;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), null, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return null;
            }
            return FabricItemTransfer.simulateExtract(level, pos, FabricCapabilitySupport.parseSide(side),
                    slot, count);
        });
    }
}

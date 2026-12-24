package com.luatweaker.neoforge.capability;

import com.luatweaker.api.pal.IPlatformTransfer;
import com.luatweaker.common.interaction.ServerLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** NeoForge dry-run/slot-aware transfer bridge backed by capability simulate flags. */
public class NeoForgeTransferCapability implements IPlatformTransfer {

    @Override
    public int simulateInsertEnergy(@NotNull String dimension, int x, int y, int z, int amount,
                                    @Nullable String side) {
        if (amount <= 0) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK,
                    pos, CapabilitySupport.parseSide(side));
            return storage == null ? 0 : storage.receiveEnergy(amount, true);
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
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK,
                    pos, CapabilitySupport.parseSide(side));
            return storage == null ? 0 : storage.extractEnergy(amount, true);
        });
    }

    @Override
    public int simulateFillFluid(@NotNull String dimension, int x, int y, int z,
                                 @NotNull String fluidId, int amount, @Nullable String side) {
        Fluid fluid = CapabilitySupport.parseFluid(fluidId);
        if (amount <= 0 || fluid == null) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK,
                    pos, CapabilitySupport.parseSide(side));
            return handler == null ? 0
                    : handler.fill(new FluidStack(fluid, amount), IFluidHandler.FluidAction.SIMULATE);
        });
    }

    @Override
    public int simulateDrainFluid(@NotNull String dimension, int x, int y, int z,
                                  @Nullable String fluidId, int amount, @Nullable String side) {
        if (amount <= 0) {
            return 0;
        }
        boolean anyFluid = fluidId == null || fluidId.isBlank() || "*".equals(fluidId.trim());
        Fluid wanted = anyFluid ? null : CapabilitySupport.parseFluid(fluidId);
        if (!anyFluid && wanted == null) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0,
                level -> CapabilitySupport.drainFirstMatching(level, x, y, z, side, wanted, amount, true));
    }

    @Override
    public int insertItemAtSlot(@NotNull String dimension, int x, int y, int z, int slot,
                                @NotNull String itemId, int count, @Nullable String side, boolean simulate) {
        if (count <= 0) {
            return 0;
        }
        Item item = CapabilitySupport.parseItem(itemId);
        if (item == null) {
            return 0;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), 0, level -> {
            BlockPos pos = new BlockPos(x, y, z);
            if (!ServerLevels.hasLoadedChunk(level, pos)) {
                return 0;
            }
            return NeoForgeItemTransfer.insert(level, pos, CapabilitySupport.parseSide(side),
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
            return NeoForgeItemTransfer.extract(level, pos, CapabilitySupport.parseSide(side),
                    slot, count, true);
        });
    }
}

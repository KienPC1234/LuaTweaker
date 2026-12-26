package com.luatweaker.common.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Advanced low-level redstone primitives backing the Lua {@code World} service.
 */
final class WorldRedstoneOps {

    private static final int NO_SIGNAL = 0;

    private WorldRedstoneOps() {
    }

    static boolean updateComparatorOutput(@NotNull String dimension, int x, int y, int z) {
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            BlockPos pos = WorldBlockOps.pos(x, y, z);
            if (!BlockStateCodec.isChunkLoaded(level, pos.getX(), pos.getZ())) {
                return false;
            }
            level.updateNeighbourForOutputSignal(pos, level.getBlockState(pos).getBlock());
            return true;
        });
    }

    static int getDirectSignal(@NotNull String dimension, int x, int y, int z, @Nullable String direction) {
        return ServerLevels.map(ServerLevels.resolve(dimension), NO_SIGNAL,
                level -> readDirectSignal(level, WorldBlockOps.pos(x, y, z), direction));
    }

    private static int readDirectSignal(ServerLevel level, BlockPos pos, @Nullable String direction) {
        if (!BlockStateCodec.isChunkLoaded(level, pos.getX(), pos.getZ())) {
            return NO_SIGNAL;
        }
        if (direction != null && !direction.isBlank()) {
            Direction dir = Direction.byName(direction.trim().toLowerCase(Locale.ROOT));
            return dir != null ? level.getDirectSignal(pos, dir) : NO_SIGNAL;
        }
        return level.getDirectSignalTo(pos);
    }

    static boolean hasNeighborSignal(@NotNull String dimension, int x, int y, int z) {
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            BlockPos pos = WorldBlockOps.pos(x, y, z);
            return BlockStateCodec.isChunkLoaded(level, pos.getX(), pos.getZ()) && level.hasNeighborSignal(pos);
        });
    }

    static int getAnalogOutputSignal(@NotNull String dimension, int x, int y, int z) {
        return ServerLevels.map(ServerLevels.resolve(dimension), NO_SIGNAL, level -> {
            BlockPos pos = WorldBlockOps.pos(x, y, z);
            if (!BlockStateCodec.isChunkLoaded(level, pos.getX(), pos.getZ())) {
                return NO_SIGNAL;
            }
            BlockState state = level.getBlockState(pos);
            return state.getAnalogOutputSignal(level, pos);
        });
    }
}

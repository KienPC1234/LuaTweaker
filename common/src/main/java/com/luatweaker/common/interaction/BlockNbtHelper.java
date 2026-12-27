package com.luatweaker.common.interaction;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Block-entity NBT and string-attribute read/write helpers for
 * {@link MinecraftInteractableBlock}.
 */
final class BlockNbtHelper {

    private static final int BLOCK_UPDATE_FLAGS = 3;

    private BlockNbtHelper() {
    }

    @NotNull
    static String readNbt(ServerLevel level, BlockPos pos) {
        CompoundTag tag = readTag(level, pos);
        return tag == null ? "{}" : tag.toString();
    }

    static void applyNbt(ServerLevel level, BlockPos pos, String nbtJson) {
        if (!level.hasChunkAt(pos)) {
            return;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return;
        }
        try {
            saveAndSync(level, pos, blockEntity, TagParser.parseTag(nbtJson));
        } catch (CommandSyntaxException e) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "Failed to parse NBT JSON for block at ("
                            + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "): " + e.getMessage());
        }
    }

    @Nullable
    static String readAttribute(ServerLevel level, BlockPos pos, String key) {
        CompoundTag tag = readTag(level, pos);
        return tag != null && tag.contains(key) ? tag.get(key).getAsString() : null;
    }

    static void applyAttribute(ServerLevel level, BlockPos pos, String key, String value) {
        if (!level.hasChunkAt(pos)) {
            return;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return;
        }
        CompoundTag tag = blockEntity.saveWithFullMetadata(level.registryAccess());
        tag.putString(key, value);
        saveAndSync(level, pos, blockEntity, tag);
    }

    @Nullable
    private static CompoundTag readTag(ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity == null ? null : blockEntity.saveWithFullMetadata(level.registryAccess());
    }

    private static void saveAndSync(ServerLevel level, BlockPos pos, BlockEntity blockEntity, CompoundTag tag) {
        blockEntity.loadWithComponents(tag, level.registryAccess());
        blockEntity.setChanged();
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, BLOCK_UPDATE_FLAGS);
    }
}

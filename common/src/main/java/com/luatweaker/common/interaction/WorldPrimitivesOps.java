package com.luatweaker.common.interaction;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Low-level world and redstone primitives over loaded {@link net.minecraft.server.level.ServerLevel} instances.
 */
final class WorldPrimitivesOps {

    private static final int MIN_DELAY_TICKS = 1;
    private static final int MAX_DELAY_TICKS = 72_000;
    private static final float MIN_EXPLOSION_POWER = 0.0f;
    private static final float MAX_EXPLOSION_POWER = 64.0f;
    private static final int MIN_ITEM_COUNT = 1;
    private static final int MAX_ITEM_COUNT = 64;

    private WorldPrimitivesOps() {
    }

    static boolean updateNeighbors(@NotNull String dimension, int x, int y, int z) {
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            if (!BlockStateCodec.isChunkLoaded(level, x, z)) {
                warn("updateNeighbors skipped: chunk (" + (x >> 4) + "," + (z >> 4)
                        + ") is not loaded in " + dimension);
                return false;
            }
            BlockPos pos = new BlockPos(x, y, z);
            level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
            return true;
        });
    }

    static boolean updateChunkForced(@NotNull String dimension, int chunkX, int chunkZ, boolean forced) {
        return ServerLevels.map(ServerLevels.resolve(dimension), false,
                level -> level.setChunkForced(chunkX, chunkZ, forced));
    }

    static boolean scheduleBlockTick(@NotNull String dimension, int x, int y, int z, int delayTicks) {
        int clampedDelay = Math.clamp(delayTicks, MIN_DELAY_TICKS, MAX_DELAY_TICKS);
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            if (!BlockStateCodec.isChunkLoaded(level, x, z)) {
                warn("scheduleBlockTick skipped: chunk (" + (x >> 4) + "," + (z >> 4)
                        + ") is not loaded in " + dimension);
                return false;
            }
            BlockPos pos = new BlockPos(x, y, z);
            level.scheduleTick(pos, level.getBlockState(pos).getBlock(), clampedDelay);
            return true;
        });
    }

    static boolean createExplosion(@NotNull String dimension, double x, double y, double z,
                                   float power, boolean causesFire, boolean breakBlocks) {
        if (!areFinite(x, y, z) || !Float.isFinite(power) || power < MIN_EXPLOSION_POWER) {
            warn("createExplosion rejected invalid coordinates or power: (" + x + "," + y + "," + z
                    + ") power=" + power);
            return false;
        }
        float clampedPower = Math.clamp(power, MIN_EXPLOSION_POWER, MAX_EXPLOSION_POWER);
        Level.ExplosionInteraction interaction = breakBlocks
                ? Level.ExplosionInteraction.BLOCK
                : Level.ExplosionInteraction.NONE;
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            level.explode(null, x, y, z, clampedPower, causesFire, interaction);
            return true;
        });
    }

    static boolean strikeLightning(@NotNull String dimension, double x, double y, double z, boolean visualOnly) {
        if (!areFinite(x, y, z)) {
            warn("strikeLightning rejected non-finite coordinates: (" + x + "," + y + "," + z + ")");
            return false;
        }
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) {
                warn("strikeLightning failed to create LightningBolt entity in " + dimension);
                return false;
            }
            bolt.moveTo(x, y, z);
            bolt.setVisualOnly(visualOnly);
            return level.addFreshEntity(bolt);
        });
    }

    static boolean spawnItem(@NotNull String dimension, double x, double y, double z,
                             @NotNull String itemId, int count, double vx, double vy, double vz) {
        if (!areFinite(x, y, z) || !areFinite(vx, vy, vz)) {
            warn("spawnItem rejected non-finite position or velocity");
            return false;
        }
        if (itemId.isBlank()) {
            warn("spawnItem rejected empty item id");
            return false;
        }
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null) {
            warn("spawnItem rejected malformed item id '" + itemId + "'");
            return false;
        }
        Optional<Item> resolved = BuiltInRegistries.ITEM.getOptional(id);
        if (resolved.isEmpty() || resolved.get() == Items.AIR) {
            warn("spawnItem rejected unknown or air item id '" + itemId + "'");
            return false;
        }
        int clampedCount = Math.clamp(count, MIN_ITEM_COUNT, MAX_ITEM_COUNT);
        Item item = resolved.get();
        return ServerLevels.map(ServerLevels.resolve(dimension), false, level -> {
            ItemEntity entity = new ItemEntity(level, x, y, z, new ItemStack(item, clampedCount), vx, vy, vz);
            entity.setDeltaMovement(vx, vy, vz);
            return level.addFreshEntity(entity);
        });
    }

    private static boolean areFinite(double a, double b, double c) {
        return Double.isFinite(a) && Double.isFinite(b) && Double.isFinite(c);
    }

    private static void warn(@NotNull String message) {
        LuaTweakerLog.get().warn(LogStage.SYSTEM, "[World] " + message);
    }
}

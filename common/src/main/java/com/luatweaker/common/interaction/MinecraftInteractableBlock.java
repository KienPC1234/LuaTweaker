package com.luatweaker.common.interaction;

import com.luatweaker.api.interaction.IInteractableBlock;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.CommonServerHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public class MinecraftInteractableBlock implements IInteractableBlock {
    private final String dimension;
    private final int x;
    private final int y;
    private final int z;

    public MinecraftInteractableBlock(@NotNull String dimension, int x, int y, int z) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Nullable
    private ServerLevel getLevel() {
        return levelOf(CommonServerHolder.getServer(), dimension);
    }

    @Nullable
    private static ServerLevel levelOf(@Nullable MinecraftServer server, String dimensionId) {
        return server == null
                ? null
                : server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimensionId)));
    }

    @Nullable
    private <T> T readOr(@Nullable T fallback, @NotNull BlockReadSupport.BlockRead<T> reader) {
        return BlockReadSupport.readOr(getLevel(), new BlockPos(x, y, z), fallback, reader);
    }

    @Override
    @NotNull
    public String getId() {
        return readOr("minecraft:air",
                (level, pos) -> BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString());
    }

    @Override
    public void setId(@NotNull String blockId) {
        ServerLevels.run(getLevel(), level -> applyId(level, blockId));
    }

    private void applyId(ServerLevel level, String blockId) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.hasChunkAt(pos)) {
            return;
        }
        BlockState state = BlockStateCodec.resolve(blockId, null);
        if (state == null) {
            LuaTweakerLog.get().warn(
                    LogStage.SYSTEM,
                    "Cannot set block ID '" + blockId + "': Block does not exist in registry!");
            return;
        }
        level.setBlockAndUpdate(pos, state);
    }

    @Override
    public int getX() {
        return x;
    }

    @Override
    public int getY() {
        return y;
    }

    @Override
    public int getZ() {
        return z;
    }

    @Override
    @NotNull
    public String getDimension() {
        return dimension;
    }

    @Override
    public boolean breakBlock() {
        return readOr(false, (level, pos) -> level.destroyBlock(pos, true));
    }

    @Override
    public boolean useBlock(@NotNull Object actorEntity) {
        return actorEntity instanceof Entity mcActor && readOr(false, (level, pos) -> useOn(level, pos, mcActor));
    }

    private static boolean useOn(ServerLevel level, BlockPos pos, Entity actor) {
        if (!(actor instanceof Player player)) {
            return false;
        }
        BlockHitResult hit = new BlockHitResult(
                new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5),
                Direction.UP,
                pos,
                false);
        InteractionResult result = level.getBlockState(pos).useWithoutItem(level, player, hit);
        return result.consumesAction();
    }

    @Override
    public float getHardness() {
        return readOr(0.0f, (level, pos) -> level.getBlockState(pos).getDestroySpeed(level, pos));
    }

    @Override
    public int getLightLevel() {
        return readOr(0, (level, pos) -> level.getBlockState(pos).getLightEmission());
    }

    @Override
    public boolean isAir() {
        return readOr(true, (level, pos) -> level.getBlockState(pos).isAir());
    }

    @Override
    public boolean isSolid() {
        return readOr(false, (level, pos) -> level.getBlockState(pos).isSolid());
    }

    @Override
    public boolean isLiquid() {
        return readOr(false, (level, pos) -> !level.getFluidState(pos).isEmpty());
    }

    @Override
    public @NotNull String getNbt() {
        return readOr("{}", BlockNbtHelper::readNbt);
    }

    @Override
    public void setNbt(@NotNull String nbtJson) {
        ServerLevels.run(getLevel(), level -> BlockNbtHelper.applyNbt(level, new BlockPos(x, y, z), nbtJson));
    }

    @Override
    public String getAttribute(@NotNull String key) {
        return readOr(null, (level, pos) -> BlockNbtHelper.readAttribute(level, pos, key));
    }

    @Override
    public void setAttribute(@NotNull String key, @NotNull String value) {
        ServerLevels.run(getLevel(),
                level -> BlockNbtHelper.applyAttribute(level, new BlockPos(x, y, z), key, value));
    }

    @Override
    @NotNull
    public Object getRawBlockState() {
        return readOr(Blocks.AIR.defaultBlockState(), Level::getBlockState);
    }

    @Override
    public int getRedstoneSignal() {
        return readOr(0, SignalGetter::getBestNeighborSignal);
    }

    @Override
    public int getDirectSignal(@NotNull String side) {
        Direction dir = Direction.byName(side.toLowerCase(Locale.ROOT));
        return readOr(0, (level, pos) -> dir != null ? level.getDirectSignal(pos, dir) : 0);
    }

    @Override
    public @Nullable String getProperty(@NotNull String name) {
        return readOr(null, (level, pos) -> {
            BlockState state = level.getBlockState(pos);
            for (Property<?> prop : state.getProperties()) {
                if (prop.getName().equalsIgnoreCase(name)) {
                    return propValueToString(state, prop);
                }
            }
            return null;
        });
    }

    @Override
    public boolean applyProperty(@NotNull String name, @NotNull String value) {
        return Boolean.TRUE.equals(readOr(false, (level, pos) -> {
            BlockState state = level.getBlockState(pos);
            for (Property<?> prop : state.getProperties()) {
                if (prop.getName().equalsIgnoreCase(name)) {
                    BlockState updated = applyPropertyValue(state, prop, value);
                    if (updated != null) {
                        level.setBlockAndUpdate(pos, updated);
                        return true;
                    }
                }
            }
            return false;
        }));
    }

    @Override
    public @NotNull Map<String, String> getProperties() {
        return readOr(Map.of(), (level, pos) -> {
            BlockState state = level.getBlockState(pos);
            return state.getValues().entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            entry -> entry.getKey().getName(),
                            entry -> propValueToString(state, entry.getKey())));
        });
    }

    @Override
    public @NotNull String getBiome() {
        return readOr("minecraft:plains", (level, pos) -> level.getBiome(pos).unwrapKey()
                .map(k -> k.location().toString()).orElse("minecraft:plains"));
    }

    @Override
    public void explode(float power, boolean causesFire, boolean breakBlocks) {
        ServerLevels.run(getLevel(), level -> {
            BlockPos pos = new BlockPos(x, y, z);
            level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, power, causesFire,
                    breakBlocks ? Level.ExplosionInteraction.BLOCK
                            : Level.ExplosionInteraction.NONE);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> String propValueToString(
            BlockState state, Property<?> prop) {
        return ((Property<T>) prop)
                .getName(state.getValue((Property<T>) prop));
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState applyPropertyValue(
            BlockState state, Property<?> rawProp, String valStr) {
        Property<T> prop =
                (Property<T>) rawProp;
        Optional<T> opt = prop.getValue(valStr);
        return opt.map(val -> state.setValue(prop, val)).orElse(null);
    }
}


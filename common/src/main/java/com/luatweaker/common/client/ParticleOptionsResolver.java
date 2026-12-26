package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaTable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Resolves plain and parameterized Minecraft 1.21.1 {@link ParticleOptions}
 * from either inline string shorthand (e.g. {@code "dust #FF3300 1.5"}) or a Lua options table.
 */
final class ParticleOptionsResolver {

    private static final float DEFAULT_DUST_SCALE = 1.0f;
    private static final Vector3f DEFAULT_DUST_COLOR = new Vector3f(1.0f, 0.0f, 0.0f);
    private static final Vector3f DEFAULT_TO_COLOR = new Vector3f(1.0f, 1.0f, 1.0f);

    private ParticleOptionsResolver() {}

    @Nullable
    static ParticleOptions resolve(String particleSpec, @Nullable ILuaTable options) {
        if (particleSpec == null || particleSpec.isBlank()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "[Particle] empty particle id");
            return null;
        }
        String[] parts = particleSpec.trim().split("\\s+");
        ResourceLocation location = ParticleOptionReader.parseLocation(parts[0], "[Particle] malformed particle id '");
        if (location == null) {
            return null;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(location);
        if (type == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "[Particle] unknown particle id '" + parts[0] + "'");
            return null;
        }
        if (type instanceof ParticleOptions plain) {
            return plain;
        }
        return resolveParameterized(type, location, parts, options);
    }

    @Nullable
    private static ParticleOptions resolveParameterized(
            ParticleType<?> type, ResourceLocation location, String[] parts, @Nullable ILuaTable options) {
        if (type == ParticleTypes.DUST) {
            Vector3f color = ParticleOptionReader.readColor(options, "color", "hex", parts, 1, DEFAULT_DUST_COLOR);
            float scale = ParticleOptionReader.clampScale(
                    ParticleOptionReader.readFloat(options, "scale", parts, 2, DEFAULT_DUST_SCALE));
            return new DustParticleOptions(color, scale);
        }
        if (type == ParticleTypes.DUST_COLOR_TRANSITION) {
            Vector3f from = ParticleOptionReader.readColor(options, "fromColor", "from", parts, 1, DEFAULT_DUST_COLOR);
            Vector3f to = ParticleOptionReader.readColor(options, "toColor", "to", parts, 2, DEFAULT_TO_COLOR);
            float scale = ParticleOptionReader.clampScale(
                    ParticleOptionReader.readFloat(options, "scale", parts, 3, DEFAULT_DUST_SCALE));
            return new DustColorTransitionOptions(from, to, scale);
        }
        if (type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST) {
            Block block = resolveBlock(options, parts);
            @SuppressWarnings("unchecked")
            ParticleType<BlockParticleOption> blockType = (ParticleType<BlockParticleOption>) type;
            return new BlockParticleOption(blockType, block.defaultBlockState());
        }
        if (type == ParticleTypes.ITEM) {
            Item item = resolveItem(options, parts);
            @SuppressWarnings("unchecked")
            ParticleType<ItemParticleOption> itemType = (ParticleType<ItemParticleOption>) type;
            return new ItemParticleOption(itemType, new ItemStack(item));
        }
        if (type == ParticleTypes.SCULK_CHARGE) {
            return new SculkChargeParticleOptions(ParticleOptionReader.readFloat(options, "roll", parts, 1, 0.0f));
        }
        if (type == ParticleTypes.SHRIEK) {
            return new ShriekParticleOption(Math.max(0, (int) ParticleOptionReader.readFloat(options, "delay", parts, 1, 0.0f)));
        }
        LuaTweakerLog.get().warn(LogStage.SYSTEM,
                "[Particle] '" + location + "' requires unsupported particle options");
        return null;
    }

    private static Block resolveBlock(@Nullable ILuaTable options, String... parts) {
        String id = ParticleOptionReader.readString(options, "block", 1, parts);
        if (id == null) {
            return Blocks.STONE;
        }
        ResourceLocation loc = ParticleOptionReader.parseLocation(id, "[Particle] malformed block id '");
        if (loc == null) {
            return Blocks.STONE;
        }
        Block block = BuiltInRegistries.BLOCK.get(loc);
        return block == Blocks.AIR && !loc.equals(BuiltInRegistries.BLOCK.getKey(Blocks.AIR)) ? Blocks.STONE : block;
    }

    private static Item resolveItem(@Nullable ILuaTable options, String... parts) {
        String id = ParticleOptionReader.readString(options, "item", 1, parts);
        if (id == null) {
            return Items.STONE;
        }
        ResourceLocation loc = ParticleOptionReader.parseLocation(id, "[Particle] malformed item id '");
        if (loc == null) {
            return Items.STONE;
        }
        Item item = BuiltInRegistries.ITEM.get(loc);
        return item == Items.AIR && !loc.equals(BuiltInRegistries.ITEM.getKey(Items.AIR)) ? Items.STONE : item;
    }
}

package com.luatweaker.common.registry;

import com.luatweaker.api.pal.IPlatformRegistries;
import com.luatweaker.common.CommonServerHolder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enumerates static and (when a server is running) dynamic Minecraft
 * registries and tags so the EmmyLua stub generator can emit registry ID enums.
 */
public final class MinecraftRegistryPlatform implements IPlatformRegistries {

    @Override
    @NotNull
    public Map<String, List<String>> snapshotRegistryIds() {
        Map<String, List<String>> enums = new ConcurrentHashMap<>();
        enums.put("ItemId", ids(BuiltInRegistries.ITEM));
        enums.put("ItemTag", tagIds(BuiltInRegistries.ITEM));
        enums.put("BlockId", ids(BuiltInRegistries.BLOCK));
        enums.put("BlockTag", tagIds(BuiltInRegistries.BLOCK));
        enums.put("EntityId", ids(BuiltInRegistries.ENTITY_TYPE));
        enums.put("EntityTag", tagIds(BuiltInRegistries.ENTITY_TYPE));
        enums.put("MobEffectId", ids(BuiltInRegistries.MOB_EFFECT));
        enums.put("PotionId", ids(BuiltInRegistries.POTION));
        enums.put("FluidId", ids(BuiltInRegistries.FLUID));
        enums.put("FluidTag", tagIds(BuiltInRegistries.FLUID));
        enums.put("SoundId", ids(BuiltInRegistries.SOUND_EVENT));
        enums.put("ParticleId", ids(BuiltInRegistries.PARTICLE_TYPE));
        enums.put("AttributeId", ids(BuiltInRegistries.ATTRIBUTE));
        enums.put("CreativeTabId", ids(BuiltInRegistries.CREATIVE_MODE_TAB));

        MinecraftServer server = CommonServerHolder.getServer();
        RegistryAccess access = server != null ? server.registryAccess() : null;
        enums.put("BiomeId", access == null ? List.of() : dynamicIds(access, Registries.BIOME));
        enums.put("BiomeTag", access == null ? List.of() : dynamicTagIds(access, Registries.BIOME));
        enums.put("EnchantmentId", access == null ? List.of() : dynamicIds(access, Registries.ENCHANTMENT));
        enums.put("DamageTypeId", access == null ? List.of() : dynamicIds(access, Registries.DAMAGE_TYPE));
        enums.put("DimensionId", dimensionIds(server));
        return enums;
    }

    private static List<String> ids(Registry<?> registry) {
        List<String> result = new ArrayList<>(registry.keySet().size());
        for (ResourceLocation key : registry.keySet()) {
            result.add(key.toString());
        }
        return result;
    }

    private static List<String> tagIds(Registry<?> registry) {
        List<String> result = new ArrayList<>();
        registry.getTagNames().forEach(tagKey -> result.add("#" + tagKey.location()));
        return result;
    }

    private static List<String> dynamicIds(RegistryAccess access, ResourceKey<? extends Registry<?>> registryKey) {
        return access.registry(registryKey).map(MinecraftRegistryPlatform::ids).orElse(List.of());
    }

    private static List<String> dynamicTagIds(RegistryAccess access, ResourceKey<? extends Registry<?>> registryKey) {
        return access.registry(registryKey).map(MinecraftRegistryPlatform::tagIds).orElse(List.of());
    }

    private static List<String> dimensionIds(MinecraftServer server) {
        if (server == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (ResourceKey<Level> key : server.levelKeys()) {
            result.add(key.location().toString());
        }
        return result;
    }
}

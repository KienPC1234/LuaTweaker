package com.luatweaker.common.content.registrar;

import com.luatweaker.api.content.IEntityBuilder;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import dev.architectury.core.item.ArchitecturySpawnEggItem;
import dev.architectury.platform.Platform;
import dev.architectury.registry.client.rendering.ColorHandlerRegistry;
import dev.architectury.registry.level.entity.SpawnPlacementsRegistry;
import dev.architectury.registry.registries.Registrar;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.architectury.utils.Env;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Map;
import java.util.function.Function;

/** Registers spawn eggs, item tint colors, and spawn placements for custom entities. */
final class EntityAuxRegistrar {

    private static final String UNCHECKED = "unchecked";

    private EntityAuxRegistrar() {
    }

    @SuppressWarnings(UNCHECKED)
    static void registerSpawnPlacement(RegistrySupplier<EntityType<?>> typeHolder) {
        SpawnPlacementsRegistry.register(() -> (EntityType<Mob>) typeHolder.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING,
                Mob::checkMobSpawnRules);
    }

    @SuppressWarnings(UNCHECKED)
    static void registerSpawnEgg(Registrar<Item> itemRegistrar, IEntityBuilder builder,
                                 RegistrySupplier<EntityType<?>> typeHolder,
                                 Map<ResourceLocation, Item> createdItems,
                                 Function<String, ResourceLocation> locationParser) {
        if (!builder.hasSpawnEgg()) {
            return;
        }
        ResourceLocation eggId = locationParser.apply(builder.getId() + "_spawn_egg");
        RegistrySupplier<Item> eggHolder = itemRegistrar.register(eggId, () -> {
            Item eggItem = new ArchitecturySpawnEggItem(
                    asMobTypeHolder(typeHolder),
                    builder.getPrimaryColor(), builder.getSecondaryColor(),
                    new Item.Properties());
            createdItems.put(eggId, eggItem);
            return eggItem;
        });
        if (Platform.getEnvironment() == Env.CLIENT) {
            ColorHandlerRegistry.registerItemColors(
                    (stack, layer) -> FastColor.ARGB32.opaque(((SpawnEggItem) stack.getItem()).getColor(layer)),
                    eggHolder);
        }
        LuaTweakerLog.get().info(LogStage.SYSTEM, "Registered Custom Entity Spawn Egg Item: " + eggId);
    }

    @SuppressWarnings(UNCHECKED)
    private static RegistrySupplier<EntityType<? extends Mob>> asMobTypeHolder(
            RegistrySupplier<EntityType<?>> typeHolder) {
        return (RegistrySupplier<EntityType<? extends Mob>>) (RegistrySupplier<?>) typeHolder;
    }
}

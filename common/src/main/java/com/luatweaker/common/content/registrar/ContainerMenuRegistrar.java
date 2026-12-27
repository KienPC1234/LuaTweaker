package com.luatweaker.common.content.registrar;

import com.luatweaker.api.content.IBlockBuilder;
import com.luatweaker.common.container.ContainerSpec;
import com.luatweaker.common.container.CustomContainerMenu;
import com.luatweaker.common.container.CustomContainerRegistry;
import com.luatweaker.common.container.CustomContainerScreen;
import dev.architectury.platform.Platform;
import dev.architectury.registry.menu.MenuRegistry;
import dev.architectury.registry.registries.Registrar;
import dev.architectury.utils.Env;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

import java.util.Map;

/** Registers container menus and client screen factories for Lua-declared blocks. */
final class ContainerMenuRegistrar {

    private ContainerMenuRegistrar() {
    }

    @SuppressWarnings("unchecked")
    static void registerContainerMenu(Registrar<MenuType<?>> registrar, ResourceLocation id, IBlockBuilder builder) {
        ContainerSpec spec = ContainerSpec.from(builder);
        int slotCount = spec.rows() * spec.cols();
        MenuType<CustomContainerMenu>[] ref = new MenuType[1];
        ref[0] = new MenuType<>(
                (containerId, inventory) -> new CustomContainerMenu(
                        ref[0], containerId, inventory,
                        new SimpleContainer(slotCount), spec.rows(), spec.cols(),
                        spec.slotPositions(), spec.lockedSlots(), spec.manualSlots()),
                FeatureFlags.DEFAULT_FLAGS);
        MenuType<CustomContainerMenu> menuType = ref[0];
        CustomContainerRegistry.CONTAINER_MENUS.put(id, menuType);
        putIfPresent(CustomContainerRegistry.CONTAINER_TEXTURES, menuType, builder.getContainerTexture());
        putIfPresent(CustomContainerRegistry.CONTAINER_SLOT_TEXTURES, menuType, builder.getSlotTexture());
        if (!builder.getGuiBars().isEmpty()) {
            CustomContainerRegistry.CONTAINER_BARS.put(menuType, builder.getGuiBars());
        }
        if (!builder.getButtons().isEmpty()) {
            CustomContainerRegistry.CONTAINER_BUTTONS.put(menuType, builder.getButtons());
        }
        if (!builder.getLabels().isEmpty()) {
            CustomContainerRegistry.CONTAINER_LABELS.put(menuType, builder.getLabels());
        }
        if (Platform.getEnvironment() == Env.CLIENT) {
            MenuRegistry.registerScreenFactory(menuType, CustomContainerScreen::new);
        }
        registrar.register(id, () -> menuType);
    }

    private static <K, V> void putIfPresent(Map<K, V> target, K key, V value) {
        if (value != null) {
            target.put(key, value);
        }
    }
}

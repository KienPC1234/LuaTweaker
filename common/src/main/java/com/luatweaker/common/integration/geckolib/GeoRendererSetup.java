package com.luatweaker.common.integration.geckolib;

import com.luatweaker.integration.geo.GeoModelSpec;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.function.Consumer;

/** Applies {@link GeoModelSpec} renderer options (scale + glow layer) to every Lua geo renderer. */
public final class GeoRendererSetup {

    private GeoRendererSetup() {
    }

    public static <T extends Item & GeoAnimatable> @NotNull GeoItemRenderer<T> createItemRenderer(
            @NotNull GeoModelSpec spec, @NotNull String subtype) {
        GeoItemRenderer<T> renderer = new GeoItemRenderer<>(new LuaDynamicGeoModel<>(spec, subtype));
        apply(renderer, spec);
        return renderer;
    }

    public static @NotNull LuaGeoArmorRenderer createArmorRenderer(@NotNull GeoModelSpec spec) {
        LuaGeoArmorRenderer renderer = new LuaGeoArmorRenderer(spec);
        apply(renderer, spec);
        return renderer;
    }

    public static <T extends Item & GeoAnimatable> void apply(@NotNull GeoItemRenderer<T> renderer,
                                                              @NotNull GeoModelSpec spec) {
        configure(spec, renderer, renderer::addRenderLayer,
                () -> renderer.withScale(spec.scaleWidth(), spec.scaleHeight()));
    }

    public static <T extends Entity & GeoAnimatable> void apply(@NotNull GeoEntityRenderer<T> renderer,
                                                                @NotNull GeoModelSpec spec) {
        configure(spec, renderer, renderer::addRenderLayer,
                () -> renderer.withScale(spec.scaleWidth(), spec.scaleHeight()));
    }

    public static <T extends BlockEntity & GeoAnimatable> void apply(
            @NotNull GeoBlockRenderer<T> renderer, @NotNull GeoModelSpec spec) {
        configure(spec, renderer, renderer::addRenderLayer,
                () -> renderer.withScale(spec.scaleWidth(), spec.scaleHeight()));
    }

    public static <T extends Item & GeoItem> void apply(@NotNull GeoArmorRenderer<T> renderer,
                                                        @NotNull GeoModelSpec spec) {
        configure(spec, renderer, renderer::addRenderLayer,
                () -> renderer.withScale(spec.scaleWidth(), spec.scaleHeight()));
    }

    private static <T extends GeoAnimatable> void configure(@NotNull GeoModelSpec spec,
            @NotNull GeoRenderer<T> renderer,
            @NotNull Consumer<GeoRenderLayer<T>> layerAdder,
            @NotNull Runnable scaleSetter) {
        if (spec.scaleWidth() != 1.0f || spec.scaleHeight() != 1.0f) {
            scaleSetter.run();
        }
        if (spec.glowLayer()) {
            layerAdder.accept(new AutoGlowingGeoLayer<>(renderer));
        }
    }

    /** Shared render provider for animated items and armor pieces (item form + armor form). */
    public static class ItemRenderProvider implements GeoRenderProvider {
        private final GeoModelSpec spec;
        private final boolean armor;
        private BlockEntityWithoutLevelRenderer itemRenderer;
        private GeoArmorRenderer<?> armorRenderer;

        public ItemRenderProvider(@NotNull GeoModelSpec spec, boolean armor) {
            this.spec = spec;
            this.armor = armor;
        }

        @Override
        public @Nullable BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
            if (this.itemRenderer == null) {
                this.itemRenderer = createItemRenderer(this.spec, this.armor ? "armor" : "item");
            }
            return this.itemRenderer;
        }

        @Override
        public <T extends LivingEntity> @Nullable HumanoidModel<?> getGeoArmorRenderer(
                @Nullable T livingEntity, @NotNull ItemStack itemStack,
                @Nullable EquipmentSlot equipmentSlot, @Nullable HumanoidModel<T> original) {
            if (!this.armor) {
                return null;
            }
            if (this.armorRenderer == null) {
                this.armorRenderer = createArmorRenderer(this.spec);
            }
            return this.armorRenderer;
        }
    }
}

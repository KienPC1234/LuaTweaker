package com.luatweaker.common.integration.geckolib;

import com.luatweaker.api.content.IItemBuilder;
import com.luatweaker.common.content.registrar.ItemRegistrar;
import com.luatweaker.integration.geo.GeoModelSpec;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorMaterial;
import org.jetbrains.annotations.NotNull;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

/** Custom armor piece with GeckoLib 3D rendering in both item and equipped-armor form. */
public class LuaGeoArmorItem extends ItemRegistrar.CustomArmorItem implements GeoItem {
    private final AnimatableInstanceCache cache;
    private final GeoModelSpec geoSpec;

    public LuaGeoArmorItem(@NotNull Holder<ArmorMaterial> material, Type type, Properties props,
                           IItemBuilder builder, @NotNull GeoModelSpec geoSpec) {
        super(material, type, props, builder);
        this.geoSpec = geoSpec;
        this.cache = GeckoLibUtil.createInstanceCache(this);
        GeoItem.registerSyncedAnimatable(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        GeoControllerSupport.registerControllers(controllers, this, getGeoSpec(),
                () -> getBuilder().getGeoKeyframeHandler());
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRendererSetup.ItemRenderProvider(getGeoSpec(), true));
    }

    @NotNull
    public GeoModelSpec getGeoSpec() {
        GeoModelSpec live = getBuilder().getGeoModel();
        return live != null ? live : this.geoSpec;
    }
}

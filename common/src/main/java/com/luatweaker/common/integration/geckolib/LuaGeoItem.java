package com.luatweaker.common.integration.geckolib;

import com.luatweaker.api.content.IItemBuilder;
import com.luatweaker.common.content.registrar.ItemRegistrar;
import com.luatweaker.integration.geo.GeoModelSpec;
import org.jetbrains.annotations.NotNull;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

/**
 * Custom item with full GeckoLib 3D animated model support.
 */
public class LuaGeoItem extends ItemRegistrar.CustomGenericItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final GeoModelSpec geoSpec;

    public LuaGeoItem(Properties props, IItemBuilder builder, @NotNull GeoModelSpec geoSpec) {
        super(props, builder);
        this.geoSpec = geoSpec;
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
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
        consumer.accept(new GeoRendererSetup.ItemRenderProvider(getGeoSpec(), false));
    }

    @NotNull
    public GeoModelSpec getGeoSpec() {
        GeoModelSpec live = getBuilder().getGeoModel();
        return live != null ? live : this.geoSpec;
    }
}

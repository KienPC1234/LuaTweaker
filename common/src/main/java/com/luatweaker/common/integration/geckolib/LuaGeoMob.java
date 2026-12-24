package com.luatweaker.common.integration.geckolib;

import com.luatweaker.api.content.IEntityBuilder;
import com.luatweaker.integration.geo.GeoModelSpec;
import com.luatweaker.common.entity.LuaCustomMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Generic custom entity with full GeckoLib animation support.
 */
public class LuaGeoMob extends LuaCustomMob implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final GeoModelSpec geoSpec;
    private final IEntityBuilder builder;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public LuaGeoMob(EntityType<?> type, Level level, @NotNull GeoModelSpec geoSpec,
                     @Nullable IEntityBuilder builder) {
        super((EntityType<? extends PathfinderMob>) (EntityType) type, level);
        this.geoSpec = geoSpec;
        this.builder = builder;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        GeoControllerSupport.registerControllers(controllers, this, getGeoSpec(),
                builder == null ? null : builder::getGeoKeyframeHandler);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    @NotNull
    public GeoModelSpec getGeoSpec() {
        if (this.builder != null) {
            GeoModelSpec live = this.builder.getGeoModel();
            if (live != null) {
                return live;
            }
        }
        return this.geoSpec;
    }
}

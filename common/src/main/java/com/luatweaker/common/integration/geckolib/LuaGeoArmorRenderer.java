package com.luatweaker.common.integration.geckolib;

import com.luatweaker.integration.geo.GeoModelSpec;
import org.jetbrains.annotations.NotNull;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/**
 * Client-side GeckoLib renderer for Lua animated armor pieces.
 * Uses GeckoLib's standard armor bone names: armorHead, armorBody, armorRightArm,
 * armorLeftArm, armorRightLeg, armorLeftLeg, armorRightBoot, armorLeftBoot.
 */
public class LuaGeoArmorRenderer extends GeoArmorRenderer<LuaGeoArmorItem> {
    public LuaGeoArmorRenderer(@NotNull GeoModelSpec geoSpec) {
        super(new LuaDynamicGeoModel<>(geoSpec, "armor"));
    }
}

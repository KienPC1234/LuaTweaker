package com.luatweaker.api.interaction;

import com.luatweaker.api.annotation.LuaDefault;
import org.jetbrains.annotations.NotNull;

/** Shared GeckoLib animation trigger/stop surface for blocks, items and entities. */
public interface IGeoAnimatable {

    /** Controller name used by every Lua-created geo model. */
    String DEFAULT_CONTROLLER = "controller";

    /**
     * Triggers a GeckoLib animation on a controller.
     *
     * @param animName Animation stage name from the .animation.json
     * @param controllerName Controller name declared with :GeoController (default "controller")
     * @param speed Playback speed multiplier for this trigger (1.0 = authored speed)
     * @param loop True forces the animation to loop; false follows the animation JSON loop mode
     * @param transitionTicks Transition length in ticks; negative keeps the controller's configured transition
     * @return True when the trigger was dispatched to GeckoLib
     */
    default boolean triggerAnimation(@NotNull String animName,
            @LuaDefault(DEFAULT_CONTROLLER) @NotNull String controllerName,
            @LuaDefault("1.0") double speed,
            @LuaDefault("false") boolean loop,
            @LuaDefault("-1.0") double transitionTicks) {
        return com.luatweaker.api.pal.Platform.getInteraction()
                .triggerGeoAnimation(this, controllerName, animName, speed, loop, transitionTicks);
    }

    /**
     * Alias for {@link #triggerAnimation(String, String, double, boolean, double)}.
     */
    default boolean playAnimation(@NotNull String animName,
            @LuaDefault(DEFAULT_CONTROLLER) @NotNull String controllerName,
            @LuaDefault("1.0") double speed,
            @LuaDefault("false") boolean loop,
            @LuaDefault("-1.0") double transitionTicks) {
        return triggerAnimation(animName, controllerName, speed, loop, transitionTicks);
    }

    /** Stops a previously triggered animation on the named controller. */
    default boolean stopAnimation(@NotNull String animName,
            @LuaDefault(DEFAULT_CONTROLLER) @NotNull String controllerName) {
        return com.luatweaker.api.pal.Platform.getInteraction()
                .stopGeoAnimation(this, controllerName, animName);
    }
}

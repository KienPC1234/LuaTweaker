package com.luatweaker.integration.geo;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Specification for one GeckoLib animation controller.
 *
 * <p>Pure data: no GeckoLib/Minecraft imports, so content builders and Lua
 * bindings can carry it while the platform integration applies it.</p>
 *
 * @param name Controller name used when triggering animations (e.g. "controller", "attack")
 * @param defaultAnimation Optional default animation name to loop while no triggered animation plays
 * @param transitionTicks Transition time in ticks between animations on this controller (>= 0)
 */
public record GeoControllerSpec(
        @NotNull String name,
        @Nullable String defaultAnimation,
        int transitionTicks
) {
    /** Name of the shared default controller. */
    public static final String DEFAULT_NAME = "controller";

    public GeoControllerSpec {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("controller name cannot be null or empty");
        }
        if (transitionTicks < 0) {
            throw new IllegalArgumentException("transitionTicks cannot be negative: " + transitionTicks);
        }
    }

    public GeoControllerSpec(@NotNull String name, @Nullable String defaultAnimation) {
        this(name, defaultAnimation, 0);
    }
}

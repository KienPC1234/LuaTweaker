package com.luatweaker.api.interaction;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Neutral payload passed to a Lua keyframe callback when GeckoLib reaches a
 * sound, particle or custom-instruction keyframe in an {@code .animation.json}.
 *
 * @param kind {@link #KIND_SOUND}, {@link #KIND_PARTICLE} or {@link #KIND_CUSTOM}
 * @param animation Name of the animation stage currently running
 * @param controller Name of the controller that raised the keyframe
 * @param animationTick Controller-adjusted animation tick when the keyframe fired
 * @param instruction Sound id/instruction or custom instruction text (empty for particles)
 * @param effect Particle effect id, or null for non-particle keyframes
 * @param locator Particle locator bone name, or null for non-particle keyframes
 * @param script Particle script text, or null for non-particle keyframes
 * @param target Raw GeckoLib animatable that raised the keyframe (entity/item/block entity)
 */
public record GeoKeyframeEvent(
        @NotNull String kind,
        @NotNull String animation,
        @NotNull String controller,
        double animationTick,
        @NotNull String instruction,
        @Nullable String effect,
        @Nullable String locator,
        @Nullable String script,
        @Nullable Object target
) {
    /** Keyframe raised from a sound keyframe instruction. */
    public static final String KIND_SOUND = "sound";
    /** Keyframe raised from a particle keyframe instruction. */
    public static final String KIND_PARTICLE = "particle";
    /** Keyframe raised from a custom instruction keyframe. */
    public static final String KIND_CUSTOM = "custom";
}

package com.luatweaker.api.interaction;

import org.jetbrains.annotations.NotNull;

/** Callback invoked when a GeckoLib animation reaches a keyframe instruction. */
@FunctionalInterface
public interface GeoKeyframeHandler {
    /** Handles one keyframe event. Called on the client render thread. */
    void handle(@NotNull GeoKeyframeEvent event);
}

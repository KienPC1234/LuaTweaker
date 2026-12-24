package com.luatweaker.content;

import com.luatweaker.api.interaction.GeoKeyframeHandler;
import com.luatweaker.integration.geo.GeoControllerSpec;
import com.luatweaker.integration.geo.GeoModelSpec;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Shared GeoLib option accumulator for item/block/entity builders. */
final class GeoBuilderState {

    private String modelPath;
    private String texturePath;
    private String animationPath;
    private String defaultAnimation;
    private final List<GeoControllerSpec> controllers = new ArrayList<>();
    private boolean glowLayer;
    private float scaleWidth = 1.0f;
    private float scaleHeight = 1.0f;
    private GeoKeyframeHandler keyframeCallback;
    private GeoModelSpec cachedSpec;

    void geoModel(@NotNull String model, @Nullable String texture, @Nullable String animation,
                  @Nullable String defaultAnim) {
        this.modelPath = model;
        this.texturePath = texture;
        this.animationPath = animation;
        this.defaultAnimation = defaultAnim;
        rebuild();
    }

    void controller(@NotNull String name, @Nullable String defaultAnim, int transitionTicks) {
        GeoControllerSpec next = new GeoControllerSpec(name, defaultAnim, transitionTicks);
        boolean replaced = false;
        for (int index = 0; index < controllers.size(); index++) {
            if (controllers.get(index).name().equals(next.name())) {
                controllers.set(index, next);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            controllers.add(next);
        }
        rebuild();
    }

    void glow(boolean enabled) {
        this.glowLayer = enabled;
        rebuild();
    }

    void scale(double width, double height) {
        requirePositiveFinite("geoScale width", width);
        requirePositiveFinite("geoScale height", height);
        float widthValue = (float) width;
        float heightValue = (float) height;
        requirePositiveFinite("geoScale width", widthValue);
        requirePositiveFinite("geoScale height", heightValue);
        this.scaleWidth = widthValue;
        this.scaleHeight = heightValue;
        rebuild();
    }

    void keyframeHandler(@NotNull GeoKeyframeHandler handler) {
        this.keyframeCallback = handler;
    }

    @Nullable GeoModelSpec getSpec() {
        return cachedSpec;
    }

    @Nullable GeoKeyframeHandler getKeyframeHandler() {
        return keyframeCallback;
    }

    private void rebuild() {
        if (modelPath != null) {
            cachedSpec = new GeoModelSpec(modelPath, texturePath, animationPath,
                    defaultAnimation, controllers, glowLayer, scaleWidth, scaleHeight);
        }
    }

    private static void requirePositiveFinite(String field, double value) {
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new IllegalArgumentException(field + " must be a finite number > 0, got: " + value);
        }
    }
}

package com.luatweaker.integration.geo;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Specification for custom skeletal models and keyframe animations via GeckoLib.
 *
 * <p>Pure data: no GeckoLib/Minecraft imports, so content builders and Lua
 * bindings can carry it while the platform integration applies it.
 *
 * @param modelPath Resource location for the .geo.json model file (e.g. "luatweaker:geo/item/crystal_staff.geo.json"). Required.
 * @param texturePath Resource location for the texture file (e.g. "luatweaker:textures/item/crystal_staff.png").
 *                    Blank/null derives from the model path (same namespace, textures/ + model name + .png).
 * @param animationPath Resource location for the .animation.json file (e.g. "luatweaker:animations/item/crystal_staff.animation.json").
 *                      Blank/null derives from the model path (same namespace, animations/ + model name + .animation.json).
 * @param defaultAnimation Optional default animation name to loop automatically (e.g. "idle"), or null.
 *                         Used by the implicit default controller when no explicit controller named
 *                         {@value GeoControllerSpec#DEFAULT_NAME} exists.
 * @param controllers Optional explicit animation controllers. Duplicate names are rejected.
 * @param glowLayer Whether to add GeckoLib's auto-glowing (emissive) render layer using the
 *                  {@code _glowing} texture suffix.
 * @param scaleWidth Horizontal render scale applied by the GeckoLib renderer (1.0 = authored size)
 * @param scaleHeight Vertical render scale applied by the GeckoLib renderer (1.0 = authored size)
 */
public record GeoModelSpec(
        @NotNull String modelPath,
        @Nullable String texturePath,
        @Nullable String animationPath,
        @Nullable String defaultAnimation,
        @NotNull List<GeoControllerSpec> controllers,
        boolean glowLayer,
        float scaleWidth,
        float scaleHeight
) {
    /** Convenience constructor preserving the original single default controller behavior. */
    public GeoModelSpec(@NotNull String modelPath, @Nullable String texturePath,
                        @Nullable String animationPath, @Nullable String defaultAnimation) {
        this(modelPath, texturePath, animationPath, defaultAnimation, List.of(), false, 1.0f, 1.0f);
    }

    public GeoModelSpec {
        if (modelPath == null || modelPath.isBlank()) {
            throw new IllegalArgumentException("modelPath cannot be null or empty");
        }
        controllers = controllers == null ? List.of() : List.copyOf(controllers);
        validateControllers(controllers);
        validateScale("scaleWidth", scaleWidth);
        validateScale("scaleHeight", scaleHeight);
    }

    /** Returns a copy with {@code controller} replacing an existing controller of the same name (or appended). */
    public @NotNull GeoModelSpec withController(@NotNull GeoControllerSpec controller) {
        List<GeoControllerSpec> next = new ArrayList<>(controllers.size() + 1);
        boolean replaced = false;
        for (GeoControllerSpec existing : controllers) {
            if (existing.name().equals(controller.name())) {
                next.add(controller);
                replaced = true;
            } else {
                next.add(existing);
            }
        }
        if (!replaced) {
            next.add(controller);
        }
        return new GeoModelSpec(modelPath, texturePath, animationPath, defaultAnimation,
                next, glowLayer, scaleWidth, scaleHeight);
    }

    /** Returns a copy with the auto-glowing render layer toggled. */
    public @NotNull GeoModelSpec withGlowLayer(boolean glow) {
        return new GeoModelSpec(modelPath, texturePath, animationPath, defaultAnimation,
                controllers, glow, scaleWidth, scaleHeight);
    }

    /** Returns a copy with the renderer scale override replaced. */
    public @NotNull GeoModelSpec withScale(float width, float height) {
        return new GeoModelSpec(modelPath, texturePath, animationPath, defaultAnimation,
                controllers, glowLayer, width, height);
    }

    /**
     * Resolves the controllers the platform should register. Always returns at least one
     * controller: explicit controllers are kept in order, and the implicit default controller
     * from {@link #defaultAnimation()} is prepended when it is set and not explicitly declared.
     */
    public @NotNull List<GeoControllerSpec> effectiveControllers() {
        List<GeoControllerSpec> result = new ArrayList<>(controllers.size() + 1);
        boolean hasDefault = controllers.stream()
                .anyMatch(controller -> GeoControllerSpec.DEFAULT_NAME.equals(controller.name()));
        if (!hasDefault && defaultAnimation != null && !defaultAnimation.isBlank()) {
            result.add(new GeoControllerSpec(GeoControllerSpec.DEFAULT_NAME, defaultAnimation, 0));
        }
        result.addAll(controllers);
        if (result.isEmpty()) {
            result.add(new GeoControllerSpec(GeoControllerSpec.DEFAULT_NAME, null, 0));
        }
        return List.copyOf(result);
    }

    private static void validateControllers(List<GeoControllerSpec> controllers) {
        Set<String> names = new HashSet<>();
        for (GeoControllerSpec controller : controllers) {
            if (controller == null) {
                throw new IllegalArgumentException("controllers cannot contain null entries");
            }
            if (!names.add(controller.name())) {
                throw new IllegalArgumentException("duplicate geo controller name: " + controller.name());
            }
        }
    }

    private static void validateScale(String field, float value) {
        if (!Float.isFinite(value) || value <= 0.0f) {
            throw new IllegalArgumentException(field + " must be a finite number > 0, got: " + value);
        }
    }
}

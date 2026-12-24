package com.luatweaker.common.integration.geckolib;

import com.luatweaker.api.interaction.GeoKeyframeHandler;
import com.luatweaker.integration.geo.GeoControllerSpec;
import com.luatweaker.integration.geo.GeoModelSpec;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.function.Supplier;

/**
 * Shared animation controller factory for Lua geo items, mobs, armor and block entities.
 *
 * <p>GeckoLib only allows triggering animation names registered through
 * {@link AnimationController#triggerableAnim(String, RawAnimation)}. Lua scripts
 * trigger arbitrary names from their {@code .animation.json}, so the controller
 * below registers a name on first use and keeps each controller's default animation
 * playing between triggered animations.</p>
 *
 * <p>Trigger keys may carry per-trigger playback options (speed, forced loop,
 * transition ticks) appended by the interaction platform through
 * {@link #encodeTrigger}. Those options are decoded on the receiving client
 * before the trigger is handed to GeckoLib.</p>
 */
public final class GeoControllerSupport {

    /** Controller name used by every Lua-created geo animatable unless explicit controllers are declared. */
    public static final String DEFAULT_CONTROLLER = GeoControllerSpec.DEFAULT_NAME;

    private static final String TRIGGER_PREFIX = "__lt_geo__|";
    private static final int TRIGGER_PARTS = 4;
    private static final double MAX_SPEED_EPSILON = 1.0e-9;
    private static final String INVALID_TRIGGER = "";

    private GeoControllerSupport() {
    }

    /**
     * Decoded playback options carried by a GeckoLib trigger key.
     *
     * @param animationName Raw animation stage name from the .animation.json
     * @param speed Playback speed multiplier (>= 0)
     * @param loop True forces looping instead of the JSON loop mode
     * @param transitionTicks Transition length in ticks, or a negative value to use the controller default
     */
    record TriggerOptions(String animationName, double speed, boolean loop, double transitionTicks) {
    }

    /** Returns whether the playback arguments are safe to dispatch to GeckoLib. */
    public static boolean isValidPlayback(double speed, double transitionTicks) {
        return Double.isFinite(speed) && speed >= 0.0 && Double.isFinite(transitionTicks);
    }

    /**
     * Encodes per-trigger options into a trigger key. Returns {@code animName} unchanged
     * when all options are defaults so ordinary triggers stay readable.
     */
    public static @NotNull String encodeTrigger(@NotNull String animName, double speed, boolean loop,
                                                double transitionTicks) {
        double normalizedTransition = transitionTicks < 0.0 ? -1.0 : transitionTicks;
        boolean usesDefaults = Math.abs(speed - 1.0) < MAX_SPEED_EPSILON && !loop
                && normalizedTransition < 0.0;
        if (usesDefaults) {
            return animName;
        }
        return TRIGGER_PREFIX + speed + '|' + (loop ? '1' : '0') + '|'
                + normalizedTransition + '|' + animName;
    }

    /** Decodes a trigger key produced by {@link #encodeTrigger} (plain names pass through untouched). */
    static @NotNull TriggerOptions parseTrigger(@Nullable String rawTrigger) {
        if (rawTrigger == null) {
            return new TriggerOptions(INVALID_TRIGGER, 1.0, false, -1.0);
        }
        if (!rawTrigger.startsWith(TRIGGER_PREFIX)) {
            return new TriggerOptions(rawTrigger, 1.0, false, -1.0);
        }
        String payload = rawTrigger.substring(TRIGGER_PREFIX.length());
        String[] parts = payload.split("\\|", TRIGGER_PARTS);
        if (parts.length != TRIGGER_PARTS) {
            return new TriggerOptions(INVALID_TRIGGER, 1.0, false, -1.0);
        }
        try {
            double speed = Double.parseDouble(parts[0]);
            boolean loop = "1".equals(parts[1]);
            double transition = Double.parseDouble(parts[2]);
            String animation = parts[3];
            if (!isValidPlayback(speed, transition) || transition < 0.0 || animation.isBlank()) {
                return new TriggerOptions(INVALID_TRIGGER, 1.0, false, -1.0);
            }
            return new TriggerOptions(animation, speed, loop, transition);
        } catch (NumberFormatException e) {
            return new TriggerOptions(INVALID_TRIGGER, 1.0, false, -1.0);
        }
    }

    /** Registers the shared default-loop controller for a {@link GeoModelSpec}. */
    public static <T extends GeoAnimatable> void registerDefaultController(
            @NotNull AnimatableManager.ControllerRegistrar controllers,
            @NotNull T animatable,
            @NotNull GeoModelSpec geoSpec) {
        registerControllers(controllers, animatable, geoSpec, null);
    }

    /** Registers the shared default-loop controller for an explicit animation name. */
    public static <T extends GeoAnimatable> void registerDefaultController(
            @NotNull AnimatableManager.ControllerRegistrar controllers,
            @NotNull T animatable,
            @Nullable String defaultAnimation) {
        controllers.add(createController(animatable, defaultAnimation));
    }

    /**
     * Registers every controller declared by the spec (always at least the default controller),
     * attaching keyframe handlers resolved live from {@code handlerSupplier}.
     */
    public static <T extends GeoAnimatable> void registerControllers(
            @NotNull AnimatableManager.ControllerRegistrar controllers,
            @NotNull T animatable,
            @NotNull GeoModelSpec geoSpec,
            @Nullable Supplier<GeoKeyframeHandler> handlerSupplier) {
        for (var controllerSpec : geoSpec.effectiveControllers()) {
            controllers.add(createController(animatable, controllerSpec.name(),
                    controllerSpec.defaultAnimation(), controllerSpec.transitionTicks(), handlerSupplier));
        }
    }

    /** Builds the dynamic default controller used by every Lua geo animatable. */
    public static <T extends GeoAnimatable> @NotNull AnimationController<T> createController(
            @NotNull T animatable,
            @Nullable String defaultAnimation) {
        return createController(animatable, DEFAULT_CONTROLLER, defaultAnimation, 0, null);
    }

    /** Builds a named dynamic controller with a default loop, transition and optional keyframe handler. */
    public static <T extends GeoAnimatable> @NotNull AnimationController<T> createController(
            @NotNull T animatable,
            @NotNull String name,
            @Nullable String defaultAnimation,
            int transitionTicks,
            @Nullable Supplier<GeoKeyframeHandler> handlerSupplier) {
        RawAnimation defaultLoop = defaultAnimation == null || defaultAnimation.isBlank()
                ? null
                : RawAnimation.begin().thenLoop(defaultAnimation);
        DynamicAnimationController<T> controller = new DynamicAnimationController<>(animatable, name,
                transitionTicks, state -> {
                    AnimationController<T> current = state.getController();
                    if (current.isPlayingTriggeredAnimation()) {
                        return PlayState.CONTINUE;
                    }
                    if (current instanceof DynamicAnimationController<?> dynamic) {
                        dynamic.restorePlaybackDefaults();
                    }
                    return defaultLoop != null ? state.setAndContinue(defaultLoop) : PlayState.STOP;
                });
        controller.receiveTriggeredAnimations();
        GeoKeyframeSupport.attach(controller, handlerSupplier);
        return controller;
    }

    /**
     * Controller that accepts any animation name from Lua, registers it as a triggered
     * animation on first use, and decodes per-trigger playback options.
     */
    private static final class DynamicAnimationController<T extends GeoAnimatable>
            extends AnimationController<T> {

        private final int defaultTransitionTicks;

        DynamicAnimationController(@NotNull T animatable, @NotNull String name, int transitionTicks,
                                   @NotNull AnimationStateHandler<T> handler) {
            super(animatable, name, transitionTicks, handler);
            this.defaultTransitionTicks = transitionTicks;
        }

        @Override
        public boolean tryTriggerAnimation(String rawTrigger) {
            if (rawTrigger == null || rawTrigger.isBlank()) {
                return false;
            }
            TriggerOptions options = parseTrigger(rawTrigger);
            String animationName = options.animationName();
            if (animationName == null || animationName.isBlank()) {
                return false;
            }
            RawAnimation animation = options.loop()
                    ? RawAnimation.begin().thenLoop(animationName)
                    : RawAnimation.begin().thenPlay(animationName);
            triggerableAnimations.put(animationName, animation);
            setAnimationSpeed(options.speed());
            int transition = options.transitionTicks() >= 0.0
                    ? (int) Math.round(options.transitionTicks())
                    : defaultTransitionTicks;
            transitionLength(transition);
            return super.tryTriggerAnimation(animationName);
        }

        void restorePlaybackDefaults() {
            if (Math.abs(getAnimationSpeed() - 1.0) >= MAX_SPEED_EPSILON) {
                setAnimationSpeed(1.0);
            }
            if (this.transitionLength != defaultTransitionTicks) {
                this.transitionLength = defaultTransitionTicks;
            }
        }
    }
}

package com.luatweaker.common.integration.geckolib;

import com.luatweaker.integration.geo.GeoControllerSpec;
import com.luatweaker.integration.geo.GeoModelSpec;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.ArrayList;
import java.util.List;

/** Pins dynamic controllers, trigger option decoding and multi-controller registration. */
class GeoControllerSupportTest {

    private static final String MODEL = "luatweaker:geo/entity/test.geo.json";
    private static final String IDLE = "idle";
    private static final String ACTION = "action";
    private static final String SLASH = "slash";

    @Test
    void dynamicControllerRegistersAndTriggersArbitraryAnimationNames() {
        AnimationController<StubAnimatable> controller =
                GeoControllerSupport.createController(new StubAnimatable(), IDLE);

        List<Object> results = List.of(
                controller.getName(),
                controller.tryTriggerAnimation("punch"),
                controller.getTriggeredAnimation() != null,
                controller.tryTriggerAnimation("kick"),
                controller.tryTriggerAnimation(" "));
        Assertions.assertEquals(
                List.of(GeoControllerSupport.DEFAULT_CONTROLLER, true, true, true, false), results,
                "Lua animation names must be triggerable on first use and blank names rejected");
    }

    @Test
    void registerDefaultControllerAddsExactlyOneController() {
        List<AnimationController<? extends GeoAnimatable>> controllers = new ArrayList<>();
        AnimatableManager.ControllerRegistrar registrar = new AnimatableManager.ControllerRegistrar(controllers);
        GeoControllerSupport.registerDefaultController(registrar, new StubAnimatable(), IDLE);

        Assertions.assertEquals(List.of(1, GeoControllerSupport.DEFAULT_CONTROLLER),
                List.of(controllers.size(), controllers.get(0).getName()),
                "the default registrar must add one controller with the shared name");
    }

    @Test
    void specRegistersAllDeclaredControllersInOrder() {
        GeoModelSpec spec = new GeoModelSpec(MODEL, null, null, IDLE,
                List.of(new GeoControllerSpec(ACTION, "swing", 3)), false, 1.0f, 1.0f);
        List<AnimationController<? extends GeoAnimatable>> controllers = new ArrayList<>();
        AnimatableManager.ControllerRegistrar registrar = new AnimatableManager.ControllerRegistrar(controllers);
        GeoControllerSupport.registerControllers(registrar, new StubAnimatable(), spec, null);

        Assertions.assertEquals(
                List.of(2, GeoControllerSpec.DEFAULT_NAME, ACTION, true),
                List.of(controllers.size(), controllers.get(0).getName(), controllers.get(1).getName(),
                        controllers.get(1).tryTriggerAnimation("cast")),
                "every declared controller must be registered in order and accept dynamic names");
    }

    @Test
    void encodedTriggerAppliesSpeedLoopAndTransition() {
        AnimationController<StubAnimatable> controller =
                GeoControllerSupport.createController(new StubAnimatable(), ACTION, IDLE, 2, null);
        String key = GeoControllerSupport.encodeTrigger(SLASH, 2.5, true, 5.0);
        boolean triggered = controller.tryTriggerAnimation(key);
        RawAnimation animation = controller.getTriggeredAnimation();
        List<Object> actual = animation == null
                ? List.of(triggered, false)
                : List.of(triggered, animation.getAnimationStages().get(0).animationName(),
                        animation.getAnimationStages().get(0).loopType(), controller.getAnimationSpeed());

        Assertions.assertEquals(
                List.of(true, SLASH, Animation.LoopType.LOOP, 2.5), actual,
                "encoded playback options must reach the controller");
    }

    @Test
    void parseTriggerRoundTripsEncodedOptions() {
        String key = GeoControllerSupport.encodeTrigger(SLASH, 2.5, true, 5.0);
        GeoControllerSupport.TriggerOptions parsed = GeoControllerSupport.parseTrigger(key);

        Assertions.assertEquals(List.of(SLASH, 2.5, true, 5.0),
                List.of(parsed.animationName(), parsed.speed(), parsed.loop(), parsed.transitionTicks()),
                "parseTrigger must round-trip every option");
    }

    @Test
    void defaultTriggerKeyStaysPlainAnimationName() {
        String key = GeoControllerSupport.encodeTrigger(IDLE, 1.0, false, -1.0);
        GeoControllerSupport.TriggerOptions parsed = GeoControllerSupport.parseTrigger(key);

        Assertions.assertEquals(List.of(IDLE, IDLE, 1.0, false, true),
                List.of(key, parsed.animationName(), parsed.speed(), parsed.loop(),
                        parsed.transitionTicks() < 0),
                "a trigger with default options must stay a plain animation name");
    }

    @Test
    void invalidPlaybackOptionsAreRejected() {
        AnimationController<StubAnimatable> controller =
                GeoControllerSupport.createController(new StubAnimatable(), IDLE);

        Assertions.assertEquals(List.of(false, false, false, false),
                List.of(GeoControllerSupport.isValidPlayback(-1.0, 0.0),
                        GeoControllerSupport.isValidPlayback(Double.NaN, 0.0),
                        GeoControllerSupport.isValidPlayback(1.0, Double.NaN),
                        controller.tryTriggerAnimation("__lt_geo__|bad")),
                "invalid playback options and malformed trigger keys must be rejected");
    }

    private static final class StubAnimatable implements GeoAnimatable {
        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return null;
        }

        @Override
        public double getTick(Object object) {
            return 0;
        }
    }
}

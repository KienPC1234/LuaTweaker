package com.luatweaker.common.integration.geckolib;

import com.luatweaker.api.interaction.GeoKeyframeEvent;
import com.luatweaker.api.interaction.GeoKeyframeHandler;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.common.util.CallbackFirewall;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.keyframe.event.KeyFrameEvent;
import software.bernie.geckolib.animation.keyframe.event.builtin.AutoPlayingSoundKeyframeHandler;

import java.util.function.Supplier;

/** Attaches GeckoLib sound/particle/custom keyframe handling and bridges events to Lua handlers. */
final class GeoKeyframeSupport {

    private static final String FAILURE_PREFIX = "Geo keyframe callback failed: ";

    private GeoKeyframeSupport() {
    }

    static <T extends GeoAnimatable> void attach(@NotNull AnimationController<T> controller,
                                                 @Nullable Supplier<GeoKeyframeHandler> handlerSupplier) {
        AutoPlayingSoundKeyframeHandler<T> autoSound = new AutoPlayingSoundKeyframeHandler<>();
        controller.setSoundKeyframeHandler(event -> {
            GeoKeyframeHandler handler = resolve(handlerSupplier);
            if (handler != null) {
                dispatch(handler, GeoKeyframeEvent.KIND_SOUND,
                        event.getKeyframeData().getSound(), null, null, null, event);
                return;
            }
            CallbackFirewall.run(() -> autoSound.handle(event), LogStage.SYSTEM,
                    () -> "Geo auto sound keyframe playback failed");
        });
        if (resolve(handlerSupplier) != null) {
            controller.setParticleKeyframeHandler(event -> {
                GeoKeyframeHandler handler = resolve(handlerSupplier);
                if (handler != null) {
                    var data = event.getKeyframeData();
                    dispatch(handler, GeoKeyframeEvent.KIND_PARTICLE, data.getEffect(),
                            data.getEffect(), data.getLocator(), data.script(), event);
                }
            });
            controller.setCustomInstructionKeyframeHandler(event -> {
                GeoKeyframeHandler handler = resolve(handlerSupplier);
                if (handler != null) {
                    dispatch(handler, GeoKeyframeEvent.KIND_CUSTOM,
                            event.getKeyframeData().getInstructions(), null, null, null, event);
                }
            });
        }
    }

    private static @Nullable GeoKeyframeHandler resolve(@Nullable Supplier<GeoKeyframeHandler> supplier) {
        if (supplier == null) {
            return null;
        }
        return CallbackFirewall.supply(supplier, null, LogStage.SYSTEM,
                () -> "Geo keyframe handler lookup failed");
    }

    private static <T extends GeoAnimatable> void dispatch(@NotNull GeoKeyframeHandler handler,
                                                           @NotNull String kind,
                                                           @NotNull String instruction,
                                                           @Nullable String effect,
                                                           @Nullable String locator,
                                                           @Nullable String script,
                                                           @NotNull KeyFrameEvent<T, ?> event) {
        var current = event.getController().getCurrentAnimation();
        String animation = current == null ? "" : current.animation().name();
        GeoKeyframeEvent payload = new GeoKeyframeEvent(kind, animation,
                event.getController().getName(), event.getAnimationTick(), instruction,
                effect, locator, script, event.getAnimatable());
        CallbackFirewall.run(() -> handler.handle(payload), LogStage.SYSTEM,
                () -> FAILURE_PREFIX + kind);
    }
}

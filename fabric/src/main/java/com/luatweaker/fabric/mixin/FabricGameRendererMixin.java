package com.luatweaker.fabric.mixin;

import com.luatweaker.fabric.client.FabricCameraEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;

/**
 * Applies Lua shader FOV deltas on Fabric, matching
 * {@code ViewportEvent.ComputeFov} on NeoForge.
 */
@Mixin(GameRenderer.class)
public class FabricGameRendererMixin {

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    void applyFovDelta(Camera activeRenderInfo, float partialTicks, boolean useFOVSetting,
                       CallbackInfoReturnable<Double> cir) {
        Objects.requireNonNull(activeRenderInfo, "activeRenderInfo");
        if (!Float.isFinite(partialTicks) || !useFOVSetting) {
            return;
        }
        double updated = FabricCameraEffects.sampleFov(cir.getReturnValueD(), System.currentTimeMillis());
        if (updated != cir.getReturnValueD()) {
            cir.setReturnValue(updated);
        }
    }
}

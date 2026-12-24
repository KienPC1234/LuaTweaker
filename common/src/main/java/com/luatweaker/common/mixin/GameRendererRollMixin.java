package com.luatweaker.common.mixin;

import com.luatweaker.common.util.LoaderCheck;

import com.luatweaker.client.CameraServiceImpl;
import com.luatweaker.client.ShaderServiceImpl;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Objects;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies camera roll from {@code Shaders:setEffect('roll', ...)} and
 * {@code Camera:Shake(...)} on Fabric (NeoForge applies roll in
 * {@code ViewportEvent.ComputeCameraAngles}).
 */
@Mixin(GameRenderer.class)
public class GameRendererRollMixin {

    private static final float ZERO_ROLL = 0.0f;

    @Inject(method = "bobView", at = @At("TAIL"))
    void applyLuaCameraRoll(PoseStack poseStack, float partialTicks, CallbackInfo ci) {
        Objects.requireNonNull(ci);
        if (partialTicks < ZERO_ROLL || !LoaderCheck.isFabric()) {
            return;
        }
        float roll = ZERO_ROLL;
        float[] shaderDelta = ShaderServiceImpl.peekCameraDelta(System.currentTimeMillis());
        if (shaderDelta != null) {
            roll += shaderDelta[2];
        }
        float[] shake = CameraServiceImpl.getCameraShakeOffsets();
        if (shake != null) {
            roll += shake[2];
        }
        if (roll != ZERO_ROLL) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        }
    }
}

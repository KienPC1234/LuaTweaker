package com.luatweaker.fabric.mixin;

import com.luatweaker.fabric.client.FabricCameraEffects;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

/**
 * Applies Lua camera shake and shader camera deltas on Fabric, matching
 * {@code ViewportEvent.ComputeCameraAngles} on NeoForge.
 */
@Mixin(Camera.class)
public class FabricCameraMixin {

    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float PI = (float) Math.PI;

    @Shadow
    @Final
    private Vector3f forwards;

    @Shadow
    @Final
    private Vector3f up;

    @Shadow
    @Final
    private Vector3f left;

    @Shadow
    private float xRot;

    @Shadow
    private float yRot;

    @Shadow
    @Final
    private Quaternionf rotation;

    @Inject(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;setRotation(FF)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    void applyCameraAngles(CallbackInfo ci) {
        Objects.requireNonNull(ci, "callbackInfo");
        float[] delta = FabricCameraEffects.sampleAngleDelta(System.currentTimeMillis());
        if (delta == null) {
            return;
        }
        float yaw = this.yRot + delta[0];
        float pitch = this.xRot + delta[1];
        float roll = delta[2];
        this.yRot = yaw;
        this.xRot = pitch;
        this.rotation.rotationYXZ(PI - yaw * DEG_TO_RAD, -pitch * DEG_TO_RAD, -roll * DEG_TO_RAD);
        // Basis vectors match vanilla Camera static initializer: FORWARDS=(0,0,-1), UP=(0,1,0), LEFT=(-1,0,0).
        this.forwards.set(0.0f, 0.0f, -1.0f).rotate(this.rotation);
        this.up.set(0.0f, 1.0f, 0.0f).rotate(this.rotation);
        this.left.set(-1.0f, 0.0f, 0.0f).rotate(this.rotation);
    }
}

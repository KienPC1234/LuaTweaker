package com.luatweaker.common.mixin;

import com.luatweaker.client.CameraServiceImpl;
import com.luatweaker.client.ShaderServiceImpl;
import com.luatweaker.common.util.LoaderCheck;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

@Mixin(Camera.class)
public abstract class CameraMixin {

    private static final float ZERO_OFFSET = 0.0f;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float PI = (float) Math.PI;
    private static final int YAW_INDEX = 0;
    private static final int PITCH_INDEX = 1;
    private static final int ROLL_INDEX = 2;

    @Shadow
    float xRot;

    @Shadow
    float yRot;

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
    @Final
    private Quaternionf rotation;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    void applyLuaCameraAngles(BlockGetter area, Entity focusedEntity, boolean thirdPerson,
                              boolean inverseView, float partialTick, CallbackInfo ci) {
        Objects.requireNonNull(area);
        Objects.requireNonNull(focusedEntity);
        Objects.requireNonNull(ci);
        if (!LoaderCheck.isFabric() || partialTick < ZERO_OFFSET) {
            return;
        }
        float[] offsets = collectOffsets();
        float yawOffset = offsets[YAW_INDEX];
        float pitchOffset = offsets[PITCH_INDEX];
        float rollOffset = offsets[ROLL_INDEX];
        if (!hasAnyOffset(yawOffset, pitchOffset, rollOffset)) {
            return;
        }
        if (hasAngleOffset(yawOffset, pitchOffset)) {
            this.setRotation(this.yRot + yawOffset, this.xRot + pitchOffset);
        }
        if (hasRollOffset(rollOffset)) {
            applyRoll(this.yRot, this.xRot, rollOffset);
        }
    }

    private static float[] collectOffsets() {
        float[] offsets = new float[3];
        addDelta(offsets, ShaderServiceImpl.peekCameraDelta(System.currentTimeMillis()));
        addDelta(offsets, CameraServiceImpl.getCameraShakeOffsets());
        return offsets;
    }

    private static void addDelta(float[] offsets, @Nullable float... delta) {
        if (delta == null) {
            return;
        }
        offsets[YAW_INDEX] += delta[YAW_INDEX];
        offsets[PITCH_INDEX] += delta[PITCH_INDEX];
        offsets[ROLL_INDEX] += delta[ROLL_INDEX];
    }

    private static boolean hasAngleOffset(float yaw, float pitch) {
        return yaw != ZERO_OFFSET || pitch != ZERO_OFFSET;
    }

    private static boolean hasRollOffset(float roll) {
        return roll != ZERO_OFFSET;
    }

    private static boolean hasAnyOffset(float yaw, float pitch, float roll) {
        return hasAngleOffset(yaw, pitch) || hasRollOffset(roll);
    }

    private void applyRoll(float yaw, float pitch, float roll) {
        this.rotation.rotationYXZ(PI - yaw * DEG_TO_RAD, -pitch * DEG_TO_RAD, -roll * DEG_TO_RAD);
        this.forwards.set(0.0f, 0.0f, -1.0f).rotate(this.rotation);
        this.up.set(0.0f, 1.0f, 0.0f).rotate(this.rotation);
        this.left.set(-1.0f, 0.0f, 0.0f).rotate(this.rotation);
    }
}

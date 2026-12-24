package com.luatweaker.common.mixin;

import com.luatweaker.common.util.LoaderCheck;

import com.luatweaker.client.CameraServiceImpl;
import com.luatweaker.client.ShaderServiceImpl;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    float xRot;

    @Shadow
    float yRot;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    void applyLuaCameraAngles(BlockGetter area, Entity focusedEntity, boolean thirdPerson,
                              boolean inverseView, float partialTick, CallbackInfo ci) {
        Objects.requireNonNull(area);
        Objects.requireNonNull(focusedEntity);
        Objects.requireNonNull(ci);
        if (!LoaderCheck.isFabric() || partialTick < 0.0f) {
            return;
        }
        float yawOffset = 0.0f;
        float pitchOffset = 0.0f;
        float[] delta = ShaderServiceImpl.peekCameraDelta(System.currentTimeMillis());
        if (delta != null) {
            yawOffset += delta[0];
            pitchOffset += delta[1];
        }
        float[] shake = CameraServiceImpl.getCameraShakeOffsets();
        if (shake != null) {
            yawOffset += shake[0];
            pitchOffset += shake[1];
        }
        if (yawOffset != 0.0f || pitchOffset != 0.0f) {
            this.setRotation(this.yRot + yawOffset, this.xRot + pitchOffset);
        }
    }
}

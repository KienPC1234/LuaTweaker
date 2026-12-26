package com.luatweaker.fabric.client;

import com.luatweaker.client.CameraServiceImpl;
import com.luatweaker.client.ShaderServiceImpl;
import org.jetbrains.annotations.Nullable;

/**
 * Shared camera angle and FOV offset computation for Fabric client mixins,
 * matching {@code NeoForgeGameEvents.onComputeCameraAngles} and {@code onComputeFov}.
 */
public final class FabricCameraEffects {

    private FabricCameraEffects() {
    }

    /**
     * @param shaderDelta optional {@code [yaw, pitch, roll, fov]} array from {@link ShaderServiceImpl}
     * @param shakeDelta  optional {@code [yaw, pitch, roll]} array from {@link CameraServiceImpl}
     * @return combined {@code [yaw, pitch, roll]} delta, or {@code null} when all offsets are zero
     */
    @Nullable
    public static float[] combineAngles(float @Nullable [] shaderDelta, float @Nullable ... shakeDelta) {
        float yaw = 0.0f;
        float pitch = 0.0f;
        float roll = 0.0f;
        if (shaderDelta != null && shaderDelta.length >= 3) {
            yaw += shaderDelta[0];
            pitch += shaderDelta[1];
            roll += shaderDelta[2];
        }
        if (shakeDelta != null && shakeDelta.length >= 3) {
            yaw += shakeDelta[0];
            pitch += shakeDelta[1];
            roll += shakeDelta[2];
        }
        if (yaw == 0.0f && pitch == 0.0f && roll == 0.0f) {
            return null;
        }
        return new float[]{yaw, pitch, roll};
    }

    @Nullable
    public static float[] sampleAngleDelta(long nowMillis) {
        return combineAngles(
                ShaderServiceImpl.peekCameraDelta(nowMillis),
                CameraServiceImpl.getCameraShakeOffsets()
        );
    }

    public static double applyFovDelta(double baseFov, float @Nullable ... shaderDelta) {
        if (shaderDelta != null && shaderDelta.length >= 4 && shaderDelta[3] != 0.0f) {
            return baseFov + shaderDelta[3];
        }
        return baseFov;
    }

    public static double sampleFov(double baseFov, long nowMillis) {
        return applyFovDelta(baseFov, ShaderServiceImpl.peekCameraDelta(nowMillis));
    }
}

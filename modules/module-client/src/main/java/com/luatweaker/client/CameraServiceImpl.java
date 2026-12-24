package com.luatweaker.client;

import com.luatweaker.api.client.ICameraService;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.Nullable;

/**
 * Camera shake service. Offsets are cached per render frame (1ms resolution)
 * so separate yaw/pitch and roll hooks read consistent values within one frame.
 */
public class CameraServiceImpl implements ICameraService {

    private static final Random RANDOM = new Random();
    private static final double MAX_OFFSET = 2.0;
    private static final double HALF_RANGE = 0.5;
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final long FRAME_CACHE_NANOS = 2_000_000L;

    /** One immutable shake snapshot: the server thread writes it, the render thread reads it. */
    private record ShakeState(double intensity, long durationNanos, long startNanos) {}

    private record CachedSample(long sampleNanos, float yaw, float pitch, float roll) {}

    private static final ShakeState NO_SHAKE = new ShakeState(0.0, 0, 0);
    private static final AtomicReference<ShakeState> SHAKE_STATE = new AtomicReference<>(NO_SHAKE);
    private static final AtomicReference<CachedSample> LAST_SAMPLE = new AtomicReference<>();

    @Override
    public void shake(double intensity, double duration) {
        if (intensity <= 0 || duration <= 0) {
            stop();
            return;
        }
        // Monotonic clock: a system-time change must not cut the shake short or stick it open.
        SHAKE_STATE.set(new ShakeState(intensity, (long) (duration * NANOS_PER_SECOND),
                System.nanoTime()));
    }

    @Override
    public void stop() {
        SHAKE_STATE.set(NO_SHAKE);
        LAST_SAMPLE.set(new CachedSample(0L, 0.0f, 0.0f, 0.0f));
    }

    /** Render-thread shake offsets, or null when no shake is active or it has expired. */
    @Nullable
    public static float[] getCameraShakeOffsets() {
        return getCameraShakeOffsets(System.nanoTime());
    }

    @Nullable
    static float[] getCameraShakeOffsets(long now) {
        ShakeState state = SHAKE_STATE.get();
        long duration = state.durationNanos();
        if (duration <= 0) {
            return null;
        }

        long elapsed = now - state.startNanos();
        if (elapsed >= duration) {
            SHAKE_STATE.compareAndSet(state, NO_SHAKE);
            return null;
        }

        CachedSample cached = LAST_SAMPLE.get();
        if (cached != null && now - cached.sampleNanos() < FRAME_CACHE_NANOS) {
            return new float[] { cached.yaw(), cached.pitch(), cached.roll() };
        }

        float progress = (float) elapsed / duration;
        double currentIntensity = state.intensity() * (1.0 - progress);
        float yawOffset = (float) ((RANDOM.nextFloat() - HALF_RANGE) * MAX_OFFSET * currentIntensity);
        float pitchOffset = (float) ((RANDOM.nextFloat() - HALF_RANGE) * MAX_OFFSET * currentIntensity);
        float rollOffset = (float) ((RANDOM.nextFloat() - HALF_RANGE) * MAX_OFFSET * currentIntensity);
        LAST_SAMPLE.set(new CachedSample(now, yawOffset, pitchOffset, rollOffset));
        return new float[] { yawOffset, pitchOffset, rollOffset };
    }
}

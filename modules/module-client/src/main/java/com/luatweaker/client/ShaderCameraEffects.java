package com.luatweaker.client;

import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable atomic state and delta math for camera one-shot effects
 * ({@code kick}, {@code roll}, {@code sway}, {@code fovPunch}).
 */
final class ShaderCameraEffects {

    private static final long IDLE_TIME_MS = 0L;
    private static final double ZERO_SECONDS = 0.0;
    private static final double MILLIS_PER_SECOND = 1000.0;

    record KickState(long startMs, double strength, double directionDeg, double seconds) {
        static final KickState IDLE = new KickState(IDLE_TIME_MS, 0.0, 0.0, 0.0);
    }

    record RollState(long startMs, double degrees, double seconds) {
        static final RollState IDLE = new RollState(IDLE_TIME_MS, 0.0, 0.0);
    }

    record SwayState(long startMs, double amplitude, double seconds) {
        static final SwayState IDLE = new SwayState(IDLE_TIME_MS, 0.0, 0.0);
    }

    record FovState(long startMs, double amount, double seconds) {
        static final FovState IDLE = new FovState(IDLE_TIME_MS, 0.0, 0.0);
    }

    private static final class CameraDelta {
        float yaw;
        float pitch;
        float roll;
        float fov;
        boolean any;
    }

    private static final AtomicReference<KickState> KICK_STATE = new AtomicReference<>(KickState.IDLE);
    private static final AtomicReference<RollState> ROLL_STATE = new AtomicReference<>(RollState.IDLE);
    private static final AtomicReference<SwayState> SWAY_STATE = new AtomicReference<>(SwayState.IDLE);
    private static final AtomicReference<FovState> FOV_STATE = new AtomicReference<>(FovState.IDLE);

    private ShaderCameraEffects() {}

    static void setKick(double strength, double directionDeg, double seconds, long nowMs) {
        KICK_STATE.set(new KickState(nowMs, strength, directionDeg, seconds));
    }

    static void setRoll(double degrees, double seconds, long nowMs) {
        ROLL_STATE.set(new RollState(nowMs, degrees, seconds));
    }

    static void setSway(double amplitude, double seconds, long nowMs) {
        SWAY_STATE.set(new SwayState(nowMs, amplitude, seconds));
    }

    static void setFov(double amount, double seconds, long nowMs) {
        FOV_STATE.set(new FovState(nowMs, amount, seconds));
    }

    static void clearKick() {
        KICK_STATE.set(KickState.IDLE);
    }

    static void clearRoll() {
        ROLL_STATE.set(RollState.IDLE);
    }

    static void clearSway() {
        SWAY_STATE.set(SwayState.IDLE);
    }

    static void clearFov() {
        FOV_STATE.set(FovState.IDLE);
    }

    static void clearAll() {
        clearKick();
        clearRoll();
        clearSway();
        clearFov();
    }

    static float @Nullable [] computeDelta(long nowMs, boolean clearExpired) {
        CameraDelta delta = new CameraDelta();
        addKickDelta(delta, nowMs, clearExpired);
        addRollDelta(delta, nowMs, clearExpired);
        addSwayDelta(delta, nowMs, clearExpired);
        addFovDelta(delta, nowMs, clearExpired);
        return delta.any ? new float[] { delta.yaw, delta.pitch, delta.roll, delta.fov } : null;
    }

    private static void addKickDelta(CameraDelta delta, long nowMs, boolean clearExpired) {
        KickState state = KICK_STATE.get();
        if (state.startMs() == IDLE_TIME_MS) {
            return;
        }
        double elapsed = (nowMs - state.startMs()) / MILLIS_PER_SECOND;
        if (elapsed >= state.seconds() || state.seconds() <= ZERO_SECONDS) {
            if (clearExpired) {
                KICK_STATE.compareAndSet(state, KickState.IDLE);
            }
            return;
        }
        double falloff = 1.0 - elapsed / state.seconds();
        double radians = Math.toRadians(state.directionDeg());
        delta.yaw += (float) (state.strength() * falloff * Math.cos(radians));
        delta.pitch += (float) (state.strength() * falloff * Math.sin(radians));
        delta.any = true;
    }

    private static void addRollDelta(CameraDelta delta, long nowMs, boolean clearExpired) {
        RollState state = ROLL_STATE.get();
        if (state.startMs() == IDLE_TIME_MS) {
            return;
        }
        double elapsed = (nowMs - state.startMs()) / MILLIS_PER_SECOND;
        if (elapsed >= state.seconds() || state.seconds() <= ZERO_SECONDS) {
            if (clearExpired) {
                ROLL_STATE.compareAndSet(state, RollState.IDLE);
            }
            return;
        }
        delta.roll += (float) (state.degrees() * (1.0 - elapsed / state.seconds()));
        delta.any = true;
    }

    private static void addSwayDelta(CameraDelta delta, long nowMs, boolean clearExpired) {
        SwayState state = SWAY_STATE.get();
        if (state.startMs() == IDLE_TIME_MS) {
            return;
        }
        double elapsed = (nowMs - state.startMs()) / MILLIS_PER_SECOND;
        if (elapsed >= state.seconds() || state.seconds() <= ZERO_SECONDS) {
            if (clearExpired) {
                SWAY_STATE.compareAndSet(state, SwayState.IDLE);
            }
            return;
        }
        double phase = elapsed / state.seconds() * Math.PI * 2.0;
        delta.yaw += (float) (state.amplitude() * Math.sin(phase));
        delta.pitch += (float) (state.amplitude() * 0.6 * Math.cos(phase));
        delta.any = true;
    }

    private static void addFovDelta(CameraDelta delta, long nowMs, boolean clearExpired) {
        FovState state = FOV_STATE.get();
        if (state.startMs() == IDLE_TIME_MS) {
            return;
        }
        double elapsed = (nowMs - state.startMs()) / MILLIS_PER_SECOND;
        if (elapsed >= state.seconds() || state.seconds() <= ZERO_SECONDS) {
            if (clearExpired) {
                FOV_STATE.compareAndSet(state, FovState.IDLE);
            }
            return;
        }
        delta.fov += (float) (state.amount() * (1.0 - elapsed / state.seconds()));
        delta.any = true;
    }
}

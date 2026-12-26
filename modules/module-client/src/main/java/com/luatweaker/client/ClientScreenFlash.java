package com.luatweaker.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Screen-flash state shared by the Lua effects service and the render hook.
 *
 * <p>Deadlines use {@link System#nanoTime()} so a wall-clock correction can neither
 * cut a flash short nor leave it stuck on screen.</p>
 */
public final class ClientScreenFlash {

    private static final int RGB_HEX_LENGTH = 6;
    private static final int ARGB_HEX_LENGTH = 8;
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final int ALPHA_SHIFT = 24;
    private static final int RGB_MASK = 0x00FFFFFF;
    private static final int OPAQUE_ALPHA = 0xFF000000;

    /** One immutable flash snapshot: written on one thread, read on the render thread. */
    private record FlashState(int color, long startNanos, long durationNanos) {}

    private static final FlashState NO_FLASH = new FlashState(0, 0, 0);
    private static final AtomicReference<FlashState> FLASH = new AtomicReference<>(NO_FLASH);

    private ClientScreenFlash() {
    }

    static void start(String hexColor, double duration) {
        startAt(hexColor, duration, System.nanoTime());
    }

    /** Clears any active screen flash immediately. */
    public static void stop() {
        FLASH.set(NO_FLASH);
    }

    /** Monotonic-clock core so tests can drive expiry without sleeping or touching the wall clock. */
    static void startAt(String hexColor, double duration, long nowNanos) {
        if (hexColor == null || hexColor.isBlank()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "FlashScreen ignored: empty color");
            return;
        }
        if (!Double.isFinite(duration) || duration < 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "FlashScreen ignored: duration must be finite and non-negative, got " + duration);
            return;
        }
        Integer color = parseColor(hexColor);
        if (color == null) {
            return;
        }
        long durationNanos = (long) Math.min(duration * NANOS_PER_SECOND, Long.MAX_VALUE / 4.0);
        FLASH.set(new FlashState(color, nowNanos, durationNanos));
    }

    /** Parses #RRGGBB / #AARRGGBB (with optional 0x prefix), logging why an input is rejected. */
    private static @Nullable Integer parseColor(@NotNull String hexColor) {
        String hex = hexColor.trim();
        if (hex.startsWith("0x") || hex.startsWith("0X")) {
            hex = hex.substring(2);
        }
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        if (hex.length() != RGB_HEX_LENGTH && hex.length() != ARGB_HEX_LENGTH) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "FlashScreen ignored: expected #RRGGBB or #AARRGGBB, got '" + hexColor + "'");
            return null;
        }
        int color;
        try {
            color = (int) Long.parseLong(hex, 16);
        } catch (NumberFormatException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "FlashScreen ignored: '" + hexColor + "' is not a hex color");
            return null;
        }
        if (hex.length() == RGB_HEX_LENGTH) {
            color |= OPAQUE_ALPHA;
        }
        return color;
    }

    /** Alpha of the active flash for the render thread, or 0 when nothing is flashing. */
    public static int currentColor() {
        return colorAt(System.nanoTime());
    }

    static int colorAt(long nowNanos) {
        FlashState state = FLASH.get();
        long duration = state.durationNanos();
        if (duration <= 0) {
            return 0;
        }
        long elapsed = Math.max(0L, nowNanos - state.startNanos());
        if (elapsed >= duration) {
            FLASH.compareAndSet(state, NO_FLASH);
            return 0;
        }
        float progress = (float) elapsed / duration;
        int originalAlpha = (state.color() >> ALPHA_SHIFT) & 0xFF;
        int newAlpha = (int) (originalAlpha * (1.0f - progress));
        if (newAlpha > 0) {
            return (newAlpha << ALPHA_SHIFT) | (state.color() & RGB_MASK);
        }
        return 0;
    }
}

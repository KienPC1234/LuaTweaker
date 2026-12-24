package com.luatweaker.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Verifies the FlashScreen state machine: monotonic expiry, finite durations, alpha fade. */
class ClientEffectsFlashTest {

    private static final long START_NANOS = 10_000_000_000L;
    private static final long ONE_SECOND_NANOS = 1_000_000_000L;
    private static final int EXPECTED_OPAQUE_RED = 0xFFFF0000;
    private static final int HALF_ALPHA_MASK = 0x7F000000;

    private final ClientEffectsServiceImpl service = new ClientEffectsServiceImpl();

    @BeforeEach
    void resetFlash() {
        service.flashScreen("#000000", 0.0);
    }

    @Test
    void freshFlashUsesOpaqueAlpha() {
        ClientScreenFlash.startAt("#FF0000", 1.0, START_NANOS);

        assertEquals(EXPECTED_OPAQUE_RED, ClientScreenFlash.colorAt(START_NANOS),
                "at start a #RRGGBB flash must be opaque red");
    }

    @Test
    void flashAlphaFadesOverTime() {
        ClientScreenFlash.startAt("#FF0000", 1.0, START_NANOS);

        int halfway = ClientScreenFlash.colorAt(START_NANOS + ONE_SECOND_NANOS / 2);
        assertAll("halfway through the flash the alpha must fade",
                () -> assertNotEquals(EXPECTED_OPAQUE_RED, halfway,
                        "the flash must have faded by half its duration"),
                () -> assertEquals(HALF_ALPHA_MASK, halfway & 0x7F000000,
                        "halfway through a 0.5s fade the alpha is about 127"));
    }

    @Test
    void expiredFlashReturnsZero() {
        ClientScreenFlash.startAt("#FF0000", 1.0, START_NANOS);

        assertEquals(0, ClientScreenFlash.colorAt(START_NANOS + ONE_SECOND_NANOS + 1),
                "an expired flash must clear itself and report zero");
    }

    @Test
    void nonFiniteDurationIsIgnored() {
        ClientScreenFlash.startAt("#00FF00", Double.NaN, START_NANOS);

        assertEquals(0, ClientScreenFlash.colorAt(START_NANOS),
                "NaN duration must not schedule a flash");
    }

    @Test
    void negativeDurationIsIgnored() {
        ClientScreenFlash.startAt("#00FF00", -1.0, START_NANOS);

        assertEquals(0, ClientScreenFlash.colorAt(START_NANOS),
                "negative duration must not schedule a flash");
    }
}

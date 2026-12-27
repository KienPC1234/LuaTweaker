package com.luatweaker.common.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Non-finite volume and pitch inputs must fall back to safe audible values. */
class SoundNonFiniteTest {

    @Test
    void nanVolumeMutes() {
        assertEquals(0.0f, SoundHelper.volume(Double.NaN), 1e-9,
                "NaN volume must mute to zero");
    }

    @Test
    void positiveInfinityVolumeMutes() {
        assertEquals(0.0f, SoundHelper.volume(Double.POSITIVE_INFINITY), 1e-9,
                "positive infinity volume must mute to zero");
    }

    @Test
    void negativeInfinityVolumeMutes() {
        assertEquals(0.0f, SoundHelper.volume(Double.NEGATIVE_INFINITY), 1e-9,
                "negative infinity volume must mute to zero");
    }

    @Test
    void nanPitchDefaultsToOne() {
        assertEquals(1.0f, SoundHelper.pitch(Double.NaN), 1e-9,
                "NaN pitch must fall back to 1.0");
    }

    @Test
    void positiveInfinityPitchDefaultsToOne() {
        assertEquals(1.0f, SoundHelper.pitch(Double.POSITIVE_INFINITY), 1e-9,
                "positive infinity pitch must fall back to 1.0");
    }

    @Test
    void negativeInfinityPitchDefaultsToOne() {
        assertEquals(1.0f, SoundHelper.pitch(Double.NEGATIVE_INFINITY), 1e-9,
                "negative infinity pitch must fall back to 1.0");
    }
}

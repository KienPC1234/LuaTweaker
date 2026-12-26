package com.luatweaker.common.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Volume and pitch must stay inside the audible range. */
class SoundVolumePitchTest {

    @Test
    void negativeVolumeClampsToZero() {
        assertEquals(0.0f, SoundHelper.volume(-3.0), 1e-9,
                "a negative volume must clamp to silence");
    }

    @Test
    void normalVolumePassesThrough() {
        assertEquals(2.5f, SoundHelper.volume(2.5), 1e-9,
                "a normal volume must pass through unchanged");
    }

    @Test
    void zeroPitchClampsToMinimum() {
        assertEquals(SoundHelper.MIN_PITCH, SoundHelper.pitch(0.0), 1e-9,
                "a zero pitch must clamp to the minimum audible pitch");
    }

    @Test
    void negativePitchClampsToMinimum() {
        assertEquals(SoundHelper.MIN_PITCH, SoundHelper.pitch(-1.0), 1e-9,
                "a negative pitch must clamp to the minimum audible pitch");
    }

    @Test
    void normalPitchPassesThrough() {
        assertEquals(1.4f, SoundHelper.pitch(1.4), 1e-9,
                "a normal pitch must pass through unchanged");
    }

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

    @Test
    void categoryVolumeClampsAboveOne() {
        assertEquals(1.0f, SoundHelper.categoryVolume(2.5), 1e-9,
                "category volume slider must clamp to 1.0");
    }

    @Test
    void categoryVolumeClampsBelowZero() {
        assertEquals(0.0f, SoundHelper.categoryVolume(-0.4), 1e-9,
                "category volume slider must clamp to 0.0");
    }

    @Test
    void categoryVolumeMutesNonFiniteValues() {
        assertEquals(0.0f, SoundHelper.categoryVolume(Double.NaN), 1e-9,
                "non-finite category volume must mute to 0.0");
    }

    @Test
    void delayTicksClampsNegativeToZero() {
        assertEquals(0, SoundHelper.delayTicks(-15),
                "negative delayTicks must clamp to 0");
    }

    @Test
    void delayTicksPreservesPositiveValue() {
        assertEquals(40, SoundHelper.delayTicks(40),
                "positive delayTicks must pass through unchanged");
    }
}

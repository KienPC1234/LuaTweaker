package com.luatweaker.common.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Category volume and delayed-playback clamps. */
class SoundCategoryDelayTest {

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

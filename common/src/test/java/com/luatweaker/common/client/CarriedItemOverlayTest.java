package com.luatweaker.common.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/** The carried-item overlay used above ImGui must ignore missing graphics safely. */
class CarriedItemOverlayTest {

    @Test
    void nullGraphicsIsIgnored() {
        assertDoesNotThrow(() -> new MinecraftClientPlatform().drawCarriedItemOverlay(null, 0, 0),
                "drawing the carried overlay without graphics must be a safe no-op");
    }
}

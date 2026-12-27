package com.luatweaker.common.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

/** Non-interactive item draws share the ImGui frame guard with interactive widgets. */
class ImGuiDrawItemFrameGuardTest {

    @Test
    void drawItemIconOutsideFrameThrows() {
        assertThrows(IllegalStateException.class,
                () -> new MinecraftClientPlatform().imguiDrawItemIcon("minecraft:stone", 10.0f, 20.0f, 32, 1),
                "non-interactive item draws need a live frame for the recorded draw list");
    }
}

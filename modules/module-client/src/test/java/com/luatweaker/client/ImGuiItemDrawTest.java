package com.luatweaker.client;

import com.luatweaker.api.pal.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The ImGui service forwards non-interactive item draws with clamped size/count. */
class ImGuiItemDrawTest {

    private RecordingClient client;
    private ImGuiServiceImpl service;

    @BeforeEach
    void setUp() {
        client = new RecordingClient();
        Platform.setClient(client);
        service = new ImGuiServiceImpl();
    }

    @AfterEach
    void tearDown() {
        Platform.setClient(null);
    }

    @Test
    void drawItemIconForwardsCoordinatesAndStack() {
        service.drawItemIcon("minecraft:diamond", 12.5, 20.25, 30, 5);

        assertEquals(new RecordingClient.DrawnItem("minecraft:diamond", 12.5f, 20.25f, 30, 5),
                client.lastDrawnItem,
                "DrawItemIcon must forward item id, coordinates, size and count untouched");
    }

    @Test
    void drawItemIconClampsSizeAndCount() {
        service.drawItemIcon(null, 0.0, 0.0, -4, 0);

        assertEquals(new RecordingClient.DrawnItem("", 0.0f, 0.0f, 8, 1),
                client.lastDrawnItem,
                "null id becomes empty, size clamps to 8px and count clamps to 1");
    }

    @Test
    void drawItemIconWithoutClientIsNoOp() {
        Platform.setClient(null);

        service.drawItemIcon("minecraft:stone", 0.0, 0.0, 32, 1);

        assertNull(client.lastDrawnItem,
                "without a client the service must not dispatch to a stale platform");
    }
}

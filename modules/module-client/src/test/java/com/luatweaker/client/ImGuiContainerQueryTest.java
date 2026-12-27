package com.luatweaker.client;

import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** ImGui container slot queries delegate to the platform client and stay safe without one. */
class ImGuiContainerQueryTest {

    private static final int HIT_INDEX = 4;
    private static final String METHOD_SLOT_BOUNDS = "imguiGetContainerSlotBounds";
    private static final String METHOD_SLOT_AT = "imguiGetContainerSlotAt";
    private Map<String, Object> bounds;
    private ImGuiServiceImpl service;

    @BeforeEach
    void setUp() {
        bounds = Map.of("index", HIT_INDEX, "x", 12.0, "y", 34.0, "width", 16.0, "height", 16.0);
        IPlatformClient proxy = (IPlatformClient) Proxy.newProxyInstance(
                Thread.currentThread().getContextClassLoader(),
                new Class<?>[] {IPlatformClient.class},
                (ignored, method, args) -> {
                    if (METHOD_SLOT_BOUNDS.equals(method.getName())) {
                        int requested = (Integer) args[0];
                        return requested == HIT_INDEX ? bounds : null;
                    }
                    if (METHOD_SLOT_AT.equals(method.getName())) {
                        int hit = Math.round((Float) args[0]);
                        return hit == HIT_INDEX ? HIT_INDEX : 0;
                    }
                    return null;
                });
        Platform.setClient(proxy);
        service = new ImGuiServiceImpl();
    }

    @AfterEach
    void tearDown() {
        Platform.setClient(null);
    }

    @Test
    void slotBoundsForwardToPlatform() {
        assertSame(bounds, service.getContainerSlotBounds(HIT_INDEX),
                "GetContainerSlotBounds must return the platform rectangle for the matching slot");
    }

    @Test
    void slotAtForwardsCoordinates() {
        assertEquals(HIT_INDEX, service.getContainerSlotAt(HIT_INDEX, 0.0),
                "GetContainerSlotAt must forward the hit-test result from the platform");
    }

    @Test
    void slotBoundsWithoutClientIsNil() {
        Platform.setClient(null);

        assertNull(service.getContainerSlotBounds(1),
                "without a client GetContainerSlotBounds must report nil");
    }

    @Test
    void slotAtWithoutClientIsZero() {
        Platform.setClient(null);

        assertEquals(0, service.getContainerSlotAt(1.0, 2.0),
                "without a client GetContainerSlotAt must report no slot");
    }
}

package com.luatweaker.integration.geo;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GeoModelSpecOptionsTest {

    private static final String MODEL = "luatweaker:geo/entity/golem.geo.json";
    private static final String IDLE = "idle";
    private static final String ACTION = "action";

    @Test
    void defaultControllerComesFromDefaultAnimation() {
        GeoModelSpec spec = new GeoModelSpec(MODEL, null, null, IDLE);

        assertEquals(List.of(GeoControllerSpec.DEFAULT_NAME, IDLE, "false"),
                List.of(spec.effectiveControllers().get(0).name(),
                        spec.effectiveControllers().get(0).defaultAnimation(),
                        String.valueOf(spec.glowLayer())),
                "a spec without explicit controllers must derive the default controller");
    }

    @Test
    void explicitControllersKeepOrderAfterImplicitDefault() {
        GeoModelSpec spec = new GeoModelSpec(MODEL, null, null, IDLE,
                List.of(new GeoControllerSpec(ACTION, null, 4)), true, 1.5f, 2.0f);

        assertEquals(List.of(GeoControllerSpec.DEFAULT_NAME, ACTION, "4", "true", "2.0"),
                List.of(spec.effectiveControllers().get(0).name(),
                        spec.effectiveControllers().get(1).name(),
                        String.valueOf(spec.effectiveControllers().get(1).transitionTicks()),
                        String.valueOf(spec.glowLayer()),
                        String.valueOf(spec.scaleHeight())),
                "explicit controllers and renderer options must round-trip in order");
    }

    @Test
    void explicitDefaultControllerReplacesImplicitOne() {
        GeoControllerSpec explicit = new GeoControllerSpec(GeoControllerSpec.DEFAULT_NAME, "walk", 2);
        GeoModelSpec spec = new GeoModelSpec(MODEL, null, null, IDLE,
                List.of(explicit), false, 1.0f, 1.0f);

        assertEquals(List.of(1, "walk"),
                List.of(spec.effectiveControllers().size(),
                        spec.effectiveControllers().get(0).defaultAnimation()),
                "an explicit controller named controller must win without duplication");
    }

    @Test
    void withControllerReplacesSameNameAndPreservesOtherOptions() {
        GeoModelSpec spec = new GeoModelSpec(MODEL, null, null, IDLE)
                .withController(new GeoControllerSpec(ACTION, "attack", 1))
                .withController(new GeoControllerSpec(ACTION, "cast", 3))
                .withGlowLayer(true)
                .withScale(0.5f, 1.25f);

        assertEquals(List.of(1, "cast", "3", "true", "0.5"),
                List.of(spec.controllers().size(), spec.controllers().get(0).defaultAnimation(),
                        String.valueOf(spec.controllers().get(0).transitionTicks()),
                        String.valueOf(spec.glowLayer()), String.valueOf(spec.scaleWidth())),
                "withController must replace by name and preserve the other options");
    }

    @Test
    void duplicateControllerNamesAreRejected() {
        GeoControllerSpec first = new GeoControllerSpec(ACTION, null);
        GeoControllerSpec second = new GeoControllerSpec(ACTION, IDLE);
        assertThrows(IllegalArgumentException.class,
                () -> new GeoModelSpec(MODEL, null, null, null,
                        List.of(first, second), false, 1.0f, 1.0f),
                "duplicate controller names must be rejected");
    }

    @Test
    void nonPositiveScaleIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new GeoModelSpec(MODEL, null, null, null,
                        List.of(), false, 0.0f, 1.0f),
                "a zero renderer scale must be rejected");
    }

    @Test
    void invalidControllerDefinitionIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new GeoControllerSpec(" ", null, -1),
                "blank controller names and negative transitions must be rejected");
    }

    @Test
    void blankControllerDefaultAnimationIsTreatedAsAbsent() {
        GeoModelSpec spec = new GeoModelSpec(MODEL, null, null, "  ");

        assertNull(spec.effectiveControllers().get(0).defaultAnimation(),
                "blank default animation must not create a loop");
    }
}

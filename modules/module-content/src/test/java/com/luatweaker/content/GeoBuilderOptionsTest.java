package com.luatweaker.content;

import com.luatweaker.api.content.IBlockBuilder;
import com.luatweaker.api.content.IEntityBuilder;
import com.luatweaker.api.content.IItemBuilder;
import com.luatweaker.api.interaction.GeoKeyframeEvent;
import com.luatweaker.api.interaction.GeoKeyframeHandler;
import com.luatweaker.integration.geo.GeoControllerSpec;
import com.luatweaker.integration.geo.GeoModelSpec;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** Verifies the Lua GeckoLib builder options for controllers, glow, scale and keyframe callbacks. */
class GeoBuilderOptionsTest extends ContentFixture {

    private static final String ACTION = "action";

    private static final String GEO_SCRIPT = """
            startup:createItem('geo_blade', function(item)
                item:geoModel('geo/item/blade.geo.json', nil, nil, 'idle')
                    :geoController('action', 'swing', 5)
                    :geoGlow()
                    :geoScale(1.5, 2.0)
                    :onGeoKeyframe(function(event) _G.geoEvent = event end)
            end)
            startup:createBlock('geo_altar', function(block)
                block:geoController('action', 'open', 2)
                     :geoModel('geo/block/altar.geo.json', 'textures/block/altar.png', nil, 'idle')
                     :geoGlow(false)
                     :geoScale(0.75)
            end)
            startup:createEntity('geo_golem', function(entity)
                entity:geoModel('geo/entity/golem.geo.json', nil, nil, 'idle')
                      :geoController('attack', 'attack_idle', 3)
                      :geoController('attack', 'attack2', 4)
                      :geoScale(2)
                      :onGeoKeyframe(function(event) _G.entityGeoEvent = event end)
            end)
            """;

    @Test
    void itemBuilderKeepsControllersGlowScaleAndKeyframeHandler() {
        runGeoScript();
        IItemBuilder item = item("geo_blade");
        GeoModelSpec spec = item.getGeoModel();

        List<Object> actual = List.of();
        if (spec != null) {
            List<String> names = new ArrayList<>();
            spec.effectiveControllers().forEach(controller -> names.add(controller.name()));
            actual = List.of(names,
                    List.of(spec.controllers().get(0).defaultAnimation(),
                            String.valueOf(spec.controllers().get(0).transitionTicks())),
                    List.of(String.valueOf(spec.glowLayer()),
                            String.valueOf(spec.scaleWidth()), String.valueOf(spec.scaleHeight())),
                    List.of(String.valueOf(item.getGeoKeyframeHandler() != null)));
        }
        Assertions.assertEquals(
                List.of(List.of("controller", ACTION), List.of("swing", "5"),
                        List.of("true", "1.5", "2.0"), List.of("true")),
                actual,
                "item geo options must round-trip through the Lua builder");
    }

    @Test
    void blockBuilderAcceptsControllerDeclaredBeforeGeoModel() {
        runGeoScript();
        IBlockBuilder block = block("geo_altar");
        GeoModelSpec spec = block.getGeoModel();

        List<Object> actual = spec == null ? List.of()
                : List.of(String.valueOf(spec.glowLayer()), String.valueOf(spec.scaleWidth()),
                        String.valueOf(spec.scaleHeight()),
                        spec.effectiveControllers().get(1).name(),
                        String.valueOf(spec.effectiveControllers().get(1).transitionTicks()));
        Assertions.assertEquals(
                List.of("false", "0.75", "0.75", ACTION, "2"),
                actual,
                "controller declared before geoModel and single-arg scale must survive");
    }

    @Test
    void entityBuilderReplacesSameNamedController() {
        runGeoScript();
        IEntityBuilder entity = entity("geo_golem");
        GeoModelSpec spec = entity.getGeoModel();

        List<Object> actual = List.of();
        if (spec != null) {
            GeoControllerSpec attack = spec.effectiveControllers().stream()
                    .filter(controller -> "attack".equals(controller.name())).findFirst().orElseThrow();
            long attackCount = spec.effectiveControllers().stream()
                    .filter(controller -> "attack".equals(controller.name())).count();
            actual = List.of(attackCount, attack.defaultAnimation(),
                    String.valueOf(attack.transitionTicks()),
                    String.valueOf(entity.getGeoKeyframeHandler() != null));
        }
        Assertions.assertEquals(
                List.of(1L, "attack2", "4", "true"),
                actual,
                "duplicate controller names must be replaced and keyframes stored");
    }

    @Test
    void keyframeHandlerBuildsLuaEventTable() {
        runGeoScript();
        GeoKeyframeHandler handler = item("geo_blade").getGeoKeyframeHandler();
        Assertions.assertNotNull(handler, "the item keyframe handler must exist");

        handler.handle(new GeoKeyframeEvent(GeoKeyframeEvent.KIND_PARTICLE, "spin", "controller",
                1.25, "flame", "flame", "hand", "spark", null));
        engine.executeStringOrThrow("""
                local event = _G.geoEvent
                assert(event.Type == 'particle', 'particle kind expected')
                assert(event.Animation == 'spin', 'particle animation expected')
                assert(event.Controller == 'controller', 'particle controller expected')
                assert(event.Tick == 1.25, 'particle tick expected')
                assert(event.Instruction == 'flame', 'particle instruction expected')
                assert(event.Effect == 'flame', 'particle effect expected')
                assert(event.Locator == 'hand', 'particle locator expected')
                assert(event.Script == 'spark', 'particle script expected')
                """, "geo_keyframe_lua");

        handler.handle(new GeoKeyframeEvent(GeoKeyframeEvent.KIND_CUSTOM, "slash", ACTION,
                3.5, "cast_spell", null, null, null, null));
        engine.executeStringOrThrow("""
                local event = _G.geoEvent
                assert(event.Type == 'custom', 'custom kind expected')
                assert(event.Animation == 'slash', 'custom animation expected')
                assert(event.Controller == 'action', 'custom controller expected')
                assert(event.Tick == 3.5, 'custom tick expected')
                assert(event.Instruction == 'cast_spell', 'custom instruction expected')
                assert(event.Effect == nil, 'non-particle event must omit Effect')
                """, "geo_keyframe_lua_custom");
    }

    @Test
    void invalidGeoScaleFailsLoudly() {
        Assertions.assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow("""
                        startup:createItem('bad_geo', function(item)
                            item:geoModel('geo/item/bad.geo.json'):geoScale(-1)
                        end)
                        """, "geo_bad_scale"),
                "a non-positive geo scale must fail instead of writing an invalid spec");
    }

    private void runGeoScript() {
        engine.executeStringOrThrow(GEO_SCRIPT, "geo_options");
    }
}

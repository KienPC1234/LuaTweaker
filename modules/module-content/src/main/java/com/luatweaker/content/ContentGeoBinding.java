package com.luatweaker.content;

import com.luatweaker.api.content.IBlockBuilder;
import com.luatweaker.api.content.IEntityBuilder;
import com.luatweaker.api.content.IItemBuilder;
import com.luatweaker.api.interaction.GeoKeyframeEvent;
import com.luatweaker.api.interaction.GeoKeyframeHandler;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Shared Lua bindings for GeckoLib builder options (controllers, glow, scale, keyframes). */
final class ContentGeoBinding {

    private static final String CONTROLLER = "geoController";
    private static final String GLOW = "geoGlow";
    private static final String SCALE = "geoScale";
    private static final String KEYFRAME = "onGeoKeyframe";

    private ContentGeoBinding() {
    }

    static void bindItem(ILuaEngine engine, ILuaTable table, IItemBuilder builder) {
        bind(engine, table, new Options(builder::geoController, builder::geoGlow,
                builder::geoScale, builder::onGeoKeyframe));
    }

    static void bindBlock(ILuaEngine engine, ILuaTable table, IBlockBuilder builder) {
        bind(engine, table, new Options(builder::geoController, builder::geoGlow,
                builder::geoScale, builder::onGeoKeyframe));
    }

    static void bindEntity(ILuaEngine engine, ILuaTable table, IEntityBuilder builder) {
        bind(engine, table, new Options(builder::geoController, builder::geoGlow,
                builder::geoScale, builder::onGeoKeyframe));
    }

    private static void bind(ILuaEngine engine, ILuaTable table, Options options) {
        ContentBindingSupport.bindMethod(table, CONTROLLER, args -> {
            int off = LuaBinder.getOffset(args);
            ContentBindingSupport.requireArgs(args, off, 1, "geoController");
            String name = args[off].asString();
            String defaultAnim = ContentBindingSupport.hasMinArgs(args, off, 2) && !args[off + 1].isNil()
                    ? args[off + 1].asString() : null;
            int transition = ContentBindingSupport.hasMinArgs(args, off, 3)
                    ? args[off + 2].asInt() : 0;
            options.controller().set(name, defaultAnim, transition);
            return table;
        });
        ContentBindingSupport.bindMethod(table, GLOW, args -> {
            int off = LuaBinder.getOffset(args);
            boolean enabled = !ContentBindingSupport.hasMinArgs(args, off, 1) || args[off].asBoolean();
            options.glow().accept(enabled);
            return table;
        });
        ContentBindingSupport.bindMethod(table, SCALE, args -> {
            int off = LuaBinder.getOffset(args);
            ContentBindingSupport.requireArgs(args, off, 1, "geoScale");
            double width = args[off].asDouble();
            double height = ContentBindingSupport.hasMinArgs(args, off, 2)
                    ? args[off + 1].asDouble() : width;
            options.scale().accept(width, height);
            return table;
        });
        ContentBindingSupport.bindMethod(table, KEYFRAME, args -> {
            int off = LuaBinder.getOffset(args);
            ILuaValue func = args[off];
            if (func != null && func.isFunction()) {
                options.keyframe().accept(event -> ContentBindingSupport.invokeCallback(
                        engine, "geo keyframe", func, eventTable(engine, event)));
            }
            return table;
        });
    }

    private static ILuaTable eventTable(ILuaEngine engine, GeoKeyframeEvent event) {
        ILuaTable table = engine.createTable();
        table.rawset("Type", engine.wrapString(event.kind()));
        table.rawset("Animation", engine.wrapString(event.animation()));
        table.rawset("Controller", engine.wrapString(event.controller()));
        table.rawset("Tick", engine.wrapNumber(event.animationTick()));
        table.rawset("Instruction", engine.wrapString(event.instruction()));
        putIfPresent(engine, table, "Effect", event.effect());
        putIfPresent(engine, table, "Locator", event.locator());
        putIfPresent(engine, table, "Script", event.script());
        if (event.target() != null) {
            table.rawset("Target", engine.wrapDynamicJavaObject(event.target()));
        }
        return table;
    }

    private static void putIfPresent(ILuaEngine engine, ILuaTable table, String key, String value) {
        if (value != null) {
            table.rawset(key, engine.wrapString(value));
        }
    }

    @FunctionalInterface
    private interface ControllerSetter {
        void set(String name, String defaultAnimation, int transitionTicks);
    }

    private record Options(ControllerSetter controller, Consumer<Boolean> glow,
                           BiConsumer<Double, Double> scale, Consumer<GeoKeyframeHandler> keyframe) {
    }
}

package com.luatweaker.interaction;

import com.luatweaker.api.pal.IPlatformInteraction;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Pins the documented World:Transfer* argument orders and dimension prefixes. */
class WorldTransferBindingTest {

    private final List<String> calls = new ArrayList<>();
    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        InteractionLuaBinding.registerBindings(engine);
        Platform.setInteraction((IPlatformInteraction) Proxy.newProxyInstance(
                Thread.currentThread().getContextClassLoader(),
                new Class<?>[] { IPlatformInteraction.class },
                new RecordingHandler(calls)));
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
        Platform.setInteraction(null);
    }

    @Test
    void transfersAcceptLeadingDimensionAndBothItemOrders() {
        engine.executeStringOrThrow("""
                assert(World:TransferEnergy('minecraft:the_nether', {X=1, Y=2, Z=3}, {X=4, Y=5, Z=6}, 50, true) == 10)
                assert(World:TransferFluid('minecraft:the_end', {X=1, Y=2, Z=3}, {X=4, Y=5, Z=6}, 25) == 11)
                assert(World:TransferItem('minecraft:the_nether', {X=1, Y=2, Z=3}, {X=4, Y=5, Z=6}, 1, 0, 7, true) == 12)
                assert(World:TransferItem({X=1, Y=2, Z=3}, 0, {X=4, Y=5, Z=6}, 1, 16) == 12)
                """, "world_transfer_forms");

        Assertions.assertEquals(List.of(
                "energy minecraft:the_nether 1,2,3 -> 4,5,6 amount=50 sim=true",
                "fluid minecraft:the_end 1,2,3 -> 4,5,6 amount=25 sim=false",
                "item minecraft:the_nether 1,2,3[1] -> 4,5,6[0] max=7 sim=true",
                "item minecraft:overworld 1,2,3[0] -> 4,5,6[1] max=16 sim=false"),
                calls,
                "dimension-prefixed and documented item-transfer orders must reach the platform intact");
    }

    @Test
    void numericTransferEndpointsAlsoAcceptADimensionPrefix() {
        engine.executeStringOrThrow("""
                assert(World:TransferEnergy('minecraft:the_nether', 1, 2, 3, 4, 5, 6, 40, false) == 10)
                """, "world_transfer_numeric_dim");

        Assertions.assertEquals(
                "energy minecraft:the_nether 1,2,3 -> 4,5,6 amount=40 sim=false",
                calls.get(0),
                "numeric endpoints must honor a leading dimension string");
    }

    private static final class RecordingHandler implements InvocationHandler {
        private static final int FROM_X = 1;
        private static final int ENERGY_TO_X = 4;
        private static final int FROM_SLOT = 4;
        private static final int TO_X = 5;
        private static final int TRANSFER_ITEM_TO_SLOT = 8;
        private static final int TRANSFER_ITEM_MAX = 9;
        private static final int TRANSFER_ITEM_SIM = 10;

        private final List<String> calls;

        RecordingHandler(List<String> calls) {
            this.calls = calls;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            return switch (method.getName()) {
                case "transferEnergy" -> transferEnergy(args);
                case "transferFluid" -> transferFluid(args);
                case "transferItem" -> transferItem(args);
                default -> defaultValue(method.getReturnType());
            };
        }

        private Object transferEnergy(Object... args) {
            calls.add("energy " + args[0] + " " + coordinatesAt(args, FROM_X) + " -> "
                    + coordinatesAt(args, ENERGY_TO_X) + " amount=" + args[7] + " sim=" + args[8]);
            return 10;
        }

        private Object transferFluid(Object... args) {
            calls.add("fluid " + args[0] + " " + coordinatesAt(args, FROM_X) + " -> "
                    + coordinatesAt(args, ENERGY_TO_X) + " amount=" + args[7] + " sim=" + args[8]);
            return 11;
        }

        private Object transferItem(Object... args) {
            calls.add("item " + args[0] + " " + coordinatesAt(args, FROM_X) + "[" + args[FROM_SLOT] + "]"
                    + " -> " + coordinatesAt(args, TO_X) + "[" + args[TRANSFER_ITEM_TO_SLOT] + "]"
                    + " max=" + args[TRANSFER_ITEM_MAX] + " sim=" + args[TRANSFER_ITEM_SIM]);
            return 12;
        }

        private static String coordinatesAt(Object[] args, int first) {
            return args[first] + "," + args[first + 1] + "," + args[first + 2];
        }

        private static Object defaultValue(Class<?> type) {
            if (!type.isPrimitive()) {
                return null;
            }
            if (type == boolean.class) {
                return false;
            }
            if (type == long.class) {
                return 0L;
            }
            if (type == double.class) {
                return 0.0;
            }
            return 0;
        }
    }
}

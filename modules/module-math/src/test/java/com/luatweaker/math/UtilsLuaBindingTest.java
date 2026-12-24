package com.luatweaker.math;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

/** End-to-end checks for the documented {@code Utils} random helper module. */
class UtilsLuaBindingTest {

    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(true);
        MathLuaBinding.registerBindings(engine);
    }

    @Test
    void requireResolvesToTheUtilsGlobalWithEveryFunction() {
        engine.executeStringOrThrow("""
                local Utils = require('LuaTweaker.Utils')
                assert(Utils ~= nil and Utils == _G.Utils, 'require must return the Utils global')
                assert(type(Utils.Chance) == 'function' and type(Utils.chance) == 'function')
                assert(type(Utils.WeightedRandom) == 'function' and type(Utils.weightedRandom) == 'function')
                assert(type(Utils.RandomChoice) == 'function' and type(Utils.randomChoice) == 'function')
                assert(type(Utils.Shuffle) == 'function' and type(Utils.shuffle) == 'function')
                assert(type(Utils.RandomRange) == 'function' and type(Utils.randomRange) == 'function')
                """, "UtilsRequireTest");

        Assertions.assertNull(engine.getAndClearLastExecutionError(),
                "require('LuaTweaker.Utils') must resolve to the bound Utils table without errors");
    }

    @Test
    void chanceHandlesProbabilityBoundariesForDotAndColonCalls() {
        engine.executeStringOrThrow("""
                local Utils = require('LuaTweaker.Utils')
                _G._never = Utils.Chance(0.0)
                _G._always = Utils.Chance(1.0)
                _G._alwaysColon = Utils:Chance(1.0)
                """, "UtilsChanceBoundariesTest");

        Assertions.assertAll("Chance must honor deterministic boundaries",
                () -> Assertions.assertFalse(Boolean.TRUE.equals(bool("_never")),
                        "probability 0 must never succeed"),
                () -> Assertions.assertTrue(Boolean.TRUE.equals(bool("_always")),
                        "probability 1 must always succeed (dot call)"),
                () -> Assertions.assertTrue(Boolean.TRUE.equals(bool("_alwaysColon")),
                        "probability 1 must always succeed (colon call)"));
    }

    @Test
    void weightedRandomReturnsTheOnlyPositiveKeyForDotAndColonCalls() {
        engine.executeStringOrThrow("""
                local Utils = require('LuaTweaker.Utils')
                _G._dotPick = Utils.WeightedRandom({ ['minecraft:diamond'] = 0, ['minecraft:gold_ingot'] = 1 })
                _G._colonPick = Utils:WeightedRandom({ ['minecraft:iron_ingot'] = 2 })
                _G._numberPick = Utils.WeightedRandom({ [42] = 3 })
                """, "UtilsWeightedRandomTest");

        Assertions.assertAll("weightedRandom must skip zero weights and accept both call styles",
                () -> Assertions.assertEquals("minecraft:gold_ingot", string("_dotPick"),
                        "the zero-weight diamond must be skipped"),
                () -> Assertions.assertEquals("minecraft:iron_ingot", string("_colonPick"),
                        "colon call must select the weighted key"),
                () -> Assertions.assertEquals(42, engine.getGlobalEnvironment().rawget("_numberPick").asInt(),
                        "non-string keys must be returned unchanged"));
    }

    @Test
    void randomChoiceReturnsAnEntryFromANonEmptyArray() {
        engine.executeStringOrThrow("""
                local Utils = require('LuaTweaker.Utils')
                _G._choice = Utils.RandomChoice({ 'Apple', 'Banana', 'Cherry' })
                _G._colonChoice = Utils:RandomChoice({ 'Only' })
                """, "UtilsRandomChoiceTest");

        Set<String> expected = Set.of("Apple", "Banana", "Cherry");
        Assertions.assertAll("RandomChoice must return an element of the array",
                () -> Assertions.assertTrue(expected.contains(string("_choice")),
                        "the picked entry must be one of the array values"),
                () -> Assertions.assertEquals("Only", string("_colonChoice"),
                        "a single-entry array must return that entry on colon calls"));
    }

    @Test
    void invalidArgumentsFailLoudly() {
        Assertions.assertAll("malformed Utils arguments must raise Lua errors",
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.Chance(1.5)", "UtilsChanceHigh"),
                        "probability > 1 must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.Chance(-0.1)", "UtilsChanceLow"),
                        "negative probability must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.Chance(0 / 0)", "UtilsChanceNaN"),
                        "NaN probability must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.WeightedRandom({})", "UtilsWeightsEmpty"),
                        "an empty weight table must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.WeightedRandom({ a = 0 })", "UtilsWeightsZero"),
                        "all-zero weights must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.WeightedRandom({ a = -1 })", "UtilsWeightsNegative"),
                        "a negative weight must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.WeightedRandom({ a = 'x' })", "UtilsWeightsString"),
                        "a non-numeric weight must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.RandomChoice({})", "UtilsChoiceEmpty"),
                        "an empty choice array must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.Shuffle({})", "UtilsShuffleEmpty"),
                        "an empty shuffle table must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.RandomRange(2, 1)", "UtilsRangeReversed"),
                        "max < min must be rejected"),
                () -> Assertions.assertThrows(IllegalStateException.class,
                        () -> engine.executeStringOrThrow("Utils.RandomRange(0 / 0, 1)", "UtilsRangeNaN"),
                        "a non-finite bound must be rejected"));
    }

    private boolean bool(String globalName) {
        return Boolean.TRUE.equals(engine.getGlobalEnvironment().rawget(globalName).toJavaObject());
    }

    private String string(String globalName) {
        return engine.getGlobalEnvironment().rawget(globalName).asString();
    }
}

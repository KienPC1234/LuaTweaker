package com.luatweaker.math;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End-to-end checks for Utils.Shuffle and Utils.RandomRange. */
class UtilsShuffleAndRangeLuaTest {

    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(true);
        MathLuaBinding.registerBindings(engine);
    }

    @Test
    void shuffleMutatesTheArrayInPlaceAndPreservesEveryElement() {
        engine.executeStringOrThrow("""
                local Utils = require('LuaTweaker.Utils')
                local deck = { 'A', 'B', 'C', 'D', 'E' }
                _G._shuffleResult = Utils.Shuffle(deck)
                _G._deck = deck
                local pair = { 'X', 'Y' }
                Utils:Shuffle(pair)
                _G._pair = pair
                """, "UtilsShuffleTest");

        ILuaTable deck = engine.getGlobalEnvironment().rawget("_deck").asTable();
        ILuaTable pair = engine.getGlobalEnvironment().rawget("_pair").asTable();
        Set<String> deckEntries = entriesOf(deck);
        Set<String> pairEntries = entriesOf(pair);
        assertAll("shuffle must be an in-place permutation",
                () -> assertTrue(engine.getGlobalEnvironment().rawget("_shuffleResult").isNil(),
                        "Shuffle must not return a replacement table"),
                () -> assertEquals(5, deck.length(), "the array length must be preserved"),
                () -> assertEquals(Set.of("A", "B", "C", "D", "E"), deckEntries,
                        "every original element must survive the shuffle"),
                () -> assertEquals(Set.of("X", "Y"), pairEntries,
                        "colon call must shuffle the same array"));
    }

    @Test
    void randomRangeStaysInBoundsAndHonorsEqualEndpoints() {
        engine.executeStringOrThrow("""
                local Utils = require('LuaTweaker.Utils')
                _G._range = Utils.RandomRange(0.2, 0.4)
                _G._colonRange = Utils:RandomRange(-1.0, 1.0)
                _G._same = Utils.RandomRange(5.0, 5.0)
                """, "UtilsRandomRangeTest");

        double range = number("_range");
        double colonRange = number("_colonRange");
        assertAll("RandomRange must stay within [min, max)",
                () -> assertTrue(range >= 0.2 && range < 0.4,
                        "value must be in [0.2, 0.4), got: " + range),
                () -> assertTrue(colonRange >= -1.0 && colonRange < 1.0,
                        "colon call must stay in [-1, 1), got: " + colonRange),
                () -> assertEquals(5.0, number("_same"), 1.0E-9,
                        "equal endpoints must return that endpoint"));
    }

    private static Set<String> entriesOf(ILuaTable table) {
        Set<String> entries = new HashSet<>();
        for (int i = 1; i <= table.length(); i++) {
            entries.add(table.rawget(i).asString());
        }
        return entries;
    }

    private double number(String globalName) {
        return engine.getGlobalEnvironment().rawget(globalName).asDouble();
    }
}

package com.luatweaker.math;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Direct deterministic checks for {@link UtilsServiceImpl}. */
class UtilsServiceImplTest {

    @Test
    void seededServiceShufflesOnlyByPermutation() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        ILuaTable deck = engine.createTable();
        for (int i = 1; i <= 10; i++) {
            deck.rawset(i, engine.wrapString("item" + i));
        }
        UtilsServiceImpl service = new UtilsServiceImpl(new Random(12_345L));

        service.shuffle(deck);

        boolean[] seen = new boolean[11];
        for (int i = 1; i <= deck.length(); i++) {
            int number = Integer.parseInt(deck.rawget(i).asString().substring("item".length()));
            assertTrue(number >= 1 && number <= 10 && !seen[number],
                    "shuffle must keep each original entry exactly once");
            seen[number] = true;
        }
    }

    @Test
    void seededServiceStaysWithinRandomRangeBounds() {
        UtilsServiceImpl service = new UtilsServiceImpl(new Random(9_876L));
        for (int i = 0; i < 200; i++) {
            double value = service.randomRange(-2.5, 3.5);
            assertTrue(value >= -2.5 && value < 3.5,
                    "randomRange must stay in [-2.5, 3.5), got: " + value);
        }
    }

    @Test
    void directCallersGetValidationErrorsInsteadOfSilentDefaults() {
        UtilsServiceImpl service = new UtilsServiceImpl(new Random(1L));
        assertAll("direct invalid inputs must fail loudly",
                () -> assertThrows(IllegalArgumentException.class, () -> service.chance(Double.NaN),
                        "NaN probability must be rejected"),
                () -> assertThrows(IllegalArgumentException.class, () -> service.chance(2.0),
                        "probability above 1 must be rejected"),
                () -> assertThrows(IllegalArgumentException.class, () -> service.weightedRandom(null),
                        "null weights table must be rejected"),
                () -> assertThrows(IllegalArgumentException.class, () -> service.randomChoice(null),
                        "null choice table must be rejected"),
                () -> assertThrows(IllegalArgumentException.class, () -> service.shuffle(null),
                        "null shuffle table must be rejected"),
                () -> assertThrows(IllegalArgumentException.class, () -> service.randomRange(Double.NaN, 1.0),
                        "NaN range bound must be rejected"),
                () -> assertThrows(IllegalArgumentException.class, () -> service.randomRange(2.0, 1.0),
                        "reversed range must be rejected"));
    }

    @Test
    void chanceBoundariesAreDeterministic() {
        UtilsServiceImpl service = new UtilsServiceImpl(new Random(7L));

        assertAll("chance must honor the boundary probabilities",
                () -> assertFalse(service.chance(0.0), "probability 0 must always be false"),
                () -> assertTrue(service.chance(1.0), "probability 1 must always be true"));
    }
}

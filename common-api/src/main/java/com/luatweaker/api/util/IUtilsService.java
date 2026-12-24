package com.luatweaker.api.util;

import com.luatweaker.api.annotation.LuaDoc;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;

/**
 * Low-level random utility helpers for Lua scripts: chance rolls, weighted
 * selection, random array choice, in-place shuffle and ranged random numbers.
 */
@LuaDoc(description = "Random utility helpers: chance rolls, weighted selection, random choice, shuffle and ranged numbers.")
public interface IUtilsService {

    @LuaDoc(
        description = "Returns true with the given probability (0.0-1.0). 0.0 never returns true and 1.0 always returns true.",
        params = {"probability: number - value between 0.0 and 1.0"},
        returnType = "boolean"
    )
    boolean chance(double probability);

    @LuaDoc(
        description = "Picks one key from a table of key -> weight, proportional to the weights. "
            + "Weights must be finite and non-negative; at least one weight must be positive. "
            + "Works with both dot and colon calls.",
        params = {"weights: table - map of value -> non-negative weight, e.g. { diamond = 5, gold = 25 }"},
        returnType = "any"
    )
    @NotNull ILuaValue weightedRandom(@NotNull ILuaTable weights);

    @LuaDoc(
        description = "Returns one random entry from a non-empty dense 1-based array. "
            + "Works with both dot and colon calls.",
        params = {"choices: table - non-empty 1-based array"},
        returnType = "any"
    )
    @NotNull ILuaValue randomChoice(@NotNull ILuaTable choices);

    @LuaDoc(
        description = "Shuffles a dense 1-based array in place using Fisher-Yates. "
            + "Works with both dot and colon calls.",
        params = {"list: table - 1-based array to shuffle in place"}
    )
    void shuffle(@NotNull ILuaTable list);

    @LuaDoc(
        description = "Returns a random floating-point number in [min, max). Requires finite bounds with min <= max.",
        params = {"min: number - lower bound (inclusive)", "max: number - upper bound (exclusive)"},
        returnType = "number"
    )
    double randomRange(double min, double max);
}

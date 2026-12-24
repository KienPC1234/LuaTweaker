package com.luatweaker.math;

import com.luatweaker.api.util.IUtilsService;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.Random;

/**
 * Pure implementation of {@link IUtilsService}. All validation happens here so a
 * malformed argument raises a descriptive Lua error instead of silently returning
 * a misleading default.
 */
public final class UtilsServiceImpl implements IUtilsService {

    private static final double MIN_PROBABILITY = 0.0;
    private static final double MAX_PROBABILITY = 1.0;
    private static final String CHOICES_LABEL = "choices";
    private static final String LIST_LABEL = "list";

    private final Random random;

    public UtilsServiceImpl() {
        this(new Random());
    }

    /** Injectable RNG for deterministic unit tests. */
    UtilsServiceImpl(@NotNull Random random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public boolean chance(double probability) {
        requireFinite(probability, "probability");
        if (probability < MIN_PROBABILITY || probability > MAX_PROBABILITY) {
            throw new IllegalArgumentException("probability must be between "
                    + MIN_PROBABILITY + " and " + MAX_PROBABILITY + ", got: " + probability);
        }
        return random.nextDouble() < probability;
    }

    @Override
    public @NotNull ILuaValue weightedRandom(@NotNull ILuaTable weights) {
        return WeightedPicker.pick(weights, random);
    }

    @Override
    public @NotNull ILuaValue randomChoice(@NotNull ILuaTable choices) {
        if (choices == null) {
            throw new IllegalArgumentException(CHOICES_LABEL + " must be a table");
        }
        int length = requireDenseArray(choices, CHOICES_LABEL);
        return choices.rawget(random.nextInt(length) + 1);
    }

    @Override
    public void shuffle(@NotNull ILuaTable list) {
        if (list == null) {
            throw new IllegalArgumentException(LIST_LABEL + " must be a table");
        }
        int length = requireDenseArray(list, LIST_LABEL);
        for (int index = length; index > 1; index--) {
            int swapIndex = random.nextInt(index) + 1;
            if (swapIndex == index) {
                continue;
            }
            ILuaValue current = list.rawget(index);
            ILuaValue other = list.rawget(swapIndex);
            list.rawset(index, other);
            list.rawset(swapIndex, current);
        }
    }

    private static int requireDenseArray(@NotNull ILuaTable table, String label) {
        int length = table.length();
        if (length <= 0) {
            throw new IllegalArgumentException(label + " must be a non-empty 1-based array");
        }
        for (int index = 1; index <= length; index++) {
            ILuaValue entry = table.rawget(index);
            if (entry == null || entry.isNil()) {
                throw new IllegalArgumentException(label + " must be a dense 1-based array; index "
                        + index + " is missing");
            }
        }
        return length;
    }

    @Override
    public double randomRange(double min, double max) {
        requireFinite(min, "min");
        requireFinite(max, "max");
        if (max < min) {
            throw new IllegalArgumentException("max must be >= min, got: min=" + min + ", max=" + max);
        }
        if (min == max) {
            return min;
        }
        double t = random.nextDouble();
        return min * (MAX_PROBABILITY - t) + max * t;
    }

    private static void requireFinite(double value, String label) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(label + " must be finite, got: " + value);
        }
    }
}

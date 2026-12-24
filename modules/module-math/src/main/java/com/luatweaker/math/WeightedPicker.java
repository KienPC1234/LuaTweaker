package com.luatweaker.math;

import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Weighted random selection behind {@link UtilsServiceImpl#weightedRandom(ILuaTable)}. */
final class WeightedPicker {

    private static final double ZERO_WEIGHT = 0.0;
    private static final String WEIGHTS_LABEL = "weights";

    private WeightedPicker() {
    }

    static @NotNull ILuaValue pick(@NotNull ILuaTable weights, @NotNull Random random) {
        if (weights == null) {
            throw new IllegalArgumentException(WEIGHTS_LABEL + " must be a table");
        }
        List<WeightedEntry> entries = collectWeights(weights);
        if (entries.isEmpty()) {
            throw new IllegalArgumentException(
                    WEIGHTS_LABEL + " must contain at least one positive finite weight");
        }
        double total = totalWeight(entries);
        double roll = random.nextDouble() * total;
        for (WeightedEntry entry : entries) {
            roll -= entry.weight();
            if (roll < ZERO_WEIGHT) {
                return entry.key();
            }
        }
        return entries.get(entries.size() - 1).key();
    }

    private static double totalWeight(@NotNull List<WeightedEntry> entries) {
        double total = 0.0;
        for (WeightedEntry entry : entries) {
            total += entry.weight();
        }
        if (!Double.isFinite(total)) {
            throw new IllegalArgumentException(WEIGHTS_LABEL + " total weight must be finite");
        }
        return total;
    }

    private static @NotNull List<WeightedEntry> collectWeights(@NotNull ILuaTable weights) {
        Map<ILuaValue, ILuaValue> rawEntries = weights.asMap();
        List<WeightedEntry> entries = new ArrayList<>(rawEntries.size());
        for (Map.Entry<ILuaValue, ILuaValue> raw : rawEntries.entrySet()) {
            double weight = readWeight(raw.getValue());
            if (weight > ZERO_WEIGHT) {
                entries.add(new WeightedEntry(raw.getKey(), weight));
            }
        }
        return entries;
    }

    private static double readWeight(ILuaValue value) {
        if (value == null || value.isNil() || !value.isNumber()) {
            throw new IllegalArgumentException(WEIGHTS_LABEL + " values must be numbers");
        }
        double weight = value.asDouble();
        if (!Double.isFinite(weight)) {
            throw new IllegalArgumentException(WEIGHTS_LABEL + " value must be finite, got: " + weight);
        }
        if (weight < ZERO_WEIGHT) {
            throw new IllegalArgumentException(WEIGHTS_LABEL + " values must not be negative, got: " + weight);
        }
        return weight;
    }

    private record WeightedEntry(@NotNull ILuaValue key, double weight) {
    }
}

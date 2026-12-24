package com.luatweaker.core.vm;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaException;
import org.luava.runtime.LuaValue;

/**
 * Shared luava value operations used by the engine SPI adapters and the direct
 * luava binding fast paths.
 *
 * <p>Kept in one place so numeric-string coercion and integer-preserving number
 * wrapping stay byte-for-byte consistent whichever bridge layer converts a value.</p>
 */
public final class LuavaValues {

    private static final double MAX_SAFE_INTEGER = 9_007_199_254_740_992.0;

    private LuavaValues() {
    }

    /**
     * Converts a Lua value to an int with the engine's legacy numeric-string coercion.
     *
     * @param value luava value to read
     * @return integer value, or {@code 0} when the value is not numeric
     */
    public static int asInt(@NotNull LuaValue value) {
        if (value.isInteger()) {
            try {
                return (int) value.toLong();
            } catch (LuaException ignored) {
                return (int) (long) value.toDouble();
            }
        }
        if (value.isNumber()) {
            return (int) (long) value.toDouble();
        }
        Double parsed = parseNumericString(value);
        return parsed != null ? (int) parsed.longValue() : 0;
    }

    /**
     * Converts a Lua value to a long with the engine's legacy numeric-string coercion.
     *
     * @param value luava value to read
     * @return long value, or {@code 0} when the value is not numeric
     */
    public static long asLong(@NotNull LuaValue value) {
        if (value.isInteger()) {
            try {
                return value.toLong();
            } catch (LuaException ignored) {
                return (long) value.toDouble();
            }
        }
        if (value.isNumber()) {
            return (long) value.toDouble();
        }
        Double parsed = parseNumericString(value);
        return parsed != null ? parsed.longValue() : 0L;
    }

    /**
     * Converts a Lua value to a double, accepting decimal and 0x numeric strings.
     *
     * @param value luava value to read
     * @return double value, or {@code 0.0} when the value is not numeric
     */
    public static double asDouble(@NotNull LuaValue value) {
        if (value.isNumber()) {
            return value.toDouble();
        }
        Double parsed = parseNumericString(value);
        return parsed != null ? parsed : 0.0;
    }

    /**
     * @param value luava value to test
     * @return {@code true} for Lua numbers and numeric strings
     */
    public static boolean isNumeric(@NotNull LuaValue value) {
        return value.isNumber() || parseNumericString(value) != null;
    }

    /**
     * Converts a Java number to the matching Lua kind, preserving exact integers and
     * whole-number doubles that fit the Lua integer exact range.
     *
     * @param number Java number to wrap
     * @return Lua integer or float value
     */
    public static @NotNull LuaValue wrapNumber(@NotNull Number number) {
        if (number instanceof Byte || number instanceof Short
                || number instanceof Integer || number instanceof Long) {
            return LuaValue.valueOf(number.longValue());
        }
        double value = number.doubleValue();
        if (Double.isFinite(value) && value == Math.rint(value)
                && Math.abs(value) <= MAX_SAFE_INTEGER) {
            return LuaValue.valueOf((long) value);
        }
        return LuaValue.valueOf(value);
    }

    /** Returns the numeric value of a Lua string, accepting decimal and 0x hex forms. */
    private static @Nullable Double parseNumericString(@NotNull LuaValue value) {
        if (!value.isString()) {
            return null;
        }
        String text = value.toLuaString().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            if (text.startsWith("0x") || text.startsWith("0X")
                    || text.startsWith("-0x") || text.startsWith("-0X")) {
                return Long.decode(text).doubleValue();
            }
            return Double.valueOf(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

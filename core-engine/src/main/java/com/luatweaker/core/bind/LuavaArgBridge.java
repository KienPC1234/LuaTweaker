package com.luatweaker.core.bind;

import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.vm.LuavaLuaTable;
import com.luatweaker.core.vm.LuavaLuaValue;
import com.luatweaker.core.vm.LuavaValues;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaTable;
import org.luava.runtime.LuaValue;

/**
 * Direct luava-value argument conversion for the bound-service fast path.
 *
 * <p>Scalar parameters are converted straight from the luava {@link LuaValue}
 * without allocating an {@code ILuaValue} adapter; complex parameters reuse the
 * existing SPI converters so behavior stays identical.</p>
 */
final class LuavaArgBridge {

    private LuavaArgBridge() {
    }

    static @NotNull Object convertArg(@NotNull Class<?> type, @NotNull LuaValue raw) {
        if (type == String.class || type == CharSequence.class) {
            return raw.toLuaString();
        }
        if (type == boolean.class || type == Boolean.class) {
            return raw.toBoolean();
        }
        Object numeric = convertNumeric(type, raw);
        return numeric != null ? numeric : convertComplexArg(type, raw);
    }

    private static @Nullable Object convertNumeric(@NotNull Class<?> type, @NotNull LuaValue raw) {
        if (type == int.class || type == Integer.class) {
            return LuavaValues.asInt(raw);
        }
        if (type == long.class || type == Long.class) {
            return LuavaValues.asLong(raw);
        }
        if (type == double.class || type == Double.class) {
            return LuavaValues.asDouble(raw);
        }
        if (type == float.class || type == Float.class) {
            return (float) LuavaValues.asDouble(raw);
        }
        return null;
    }

    private static @NotNull Object convertComplexArg(@NotNull Class<?> type, @NotNull LuaValue raw) {
        if (type == Object.class || type == ILuaValue.class) {
            return LuavaLuaValue.wrap(raw);
        }
        if (type == ILuaTable.class) {
            if (raw instanceof LuaTable table) {
                return new LuavaLuaTable(table);
            }
            throw new IllegalStateException("Value is not a LuaTable: " + raw);
        }
        return LuaArgConverter.convertArg(type, LuavaLuaValue.wrap(raw));
    }
}

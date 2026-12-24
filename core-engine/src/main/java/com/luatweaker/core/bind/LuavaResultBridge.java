package com.luatweaker.core.bind;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.vm.LuavaLuaTable;
import com.luatweaker.core.vm.LuavaLuaValue;
import com.luatweaker.core.vm.LuavaValues;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaNil;
import org.luava.runtime.LuaUserdata;
import org.luava.runtime.LuaValue;

import java.util.List;
import java.util.Map;

/** Direct luava return-value conversion for the bound-service fast path. */
final class LuavaResultBridge {

    private LuavaResultBridge() {
    }

    static @NotNull LuaValue convertResult(@NotNull ILuaEngine engine, @NotNull Class<?> returnType,
                                           @Nullable Object result) {
        if (result == null || returnType == void.class || returnType == Void.class) {
            return LuaNil.NIL;
        }
        if (result instanceof LuaValue raw) {
            return raw;
        }
        if (result instanceof ILuaValue luaValue) {
            return unwrapSpi(luaValue);
        }
        if (result instanceof String text) {
            return LuaValue.valueOf(text);
        }
        if (result instanceof Boolean flag) {
            return LuaValue.valueOf(flag);
        }
        if (result instanceof Number number) {
            return LuavaValues.wrapNumber(number);
        }
        return convertComplexResult(engine, returnType, result);
    }

    private static @NotNull LuaValue convertComplexResult(@NotNull ILuaEngine engine, @NotNull Class<?> returnType,
                                                          @NotNull Object result) {
        if (result instanceof Map<?, ?> || result instanceof List<?>) {
            return unwrapSpi(LuaResultConverter.toLua(engine, returnType, result));
        }
        LuaBinder.ValueConverter converter = LuaResultConverter.findConverterFor(returnType, result.getClass());
        if (converter != null) {
            ILuaValue converted = converter.toLua(engine, result);
            return converted == null ? LuaNil.NIL : unwrapSpi(converted);
        }
        return new LuaUserdata(result);
    }

    private static @NotNull LuaValue unwrapSpi(@Nullable ILuaValue value) {
        if (value == null || value.isNil()) {
            return LuaNil.NIL;
        }
        if (value instanceof LuavaLuaTable table) {
            return table.getLuavaTable();
        }
        if (value instanceof LuavaLuaValue luaValue) {
            return luaValue.getLuavaValue();
        }
        throw new IllegalArgumentException(
                "Expected a LuavaLuaValue but got: " + value.getClass().getName());
    }
}

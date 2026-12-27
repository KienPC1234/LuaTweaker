package com.luatweaker.interaction;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntFunction;

/** Converts Java Map/List/primitive shapes (NbtCodec shape) to and from Lua values. */
final class InteractionConvert {

    private InteractionConvert() {
    }

    /** Recursively converts a Java Map/List/primitive (NbtCodec shape) to a Lua table/value. */
    @NotNull
    static ILuaValue wrapValue(@NotNull ILuaEngine engine, @Nullable Object value) {
        if (value instanceof String s) {
            return engine.wrapString(s);
        }
        if (value instanceof Boolean b) {
            return engine.wrapBoolean(b);
        }
        if (value instanceof Number n) {
            return wrapNumber(engine, n);
        }
        if (value instanceof byte[] bytes) {
            return wrapArray(engine, bytes.length, i -> engine.wrapNumber(bytes[i] & 0xFF));
        }
        if (value instanceof int[] ints) {
            return wrapArray(engine, ints.length, i -> engine.wrapNumber(ints[i]));
        }
        if (value instanceof long[] longs) {
            return wrapArray(engine, longs.length, i -> engine.wrapNumber(longs[i]));
        }
        if (value instanceof List<?> list) {
            return wrapList(engine, list);
        }
        if (value instanceof Map<?, ?> map) {
            return wrapMap(engine, map);
        }
        return engine.nilValue();
    }

    private static ILuaValue wrapNumber(ILuaEngine engine, Number number) {
        if (number instanceof Byte || number instanceof Short
                || number instanceof Integer || number instanceof Long) {
            return engine.wrapNumber(number.longValue());
        }
        return engine.wrapNumber(number.doubleValue());
    }

    private static ILuaValue wrapList(ILuaEngine engine, List<?> list) {
        ILuaTable listTable = engine.createTable();
        for (int i = 0; i < list.size(); i++) {
            listTable.rawset(i + 1, wrapValue(engine, list.get(i)));
        }
        return listTable;
    }

    private static ILuaValue wrapMap(ILuaEngine engine, Map<?, ?> map) {
        ILuaTable mapTable = engine.createTable();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            mapTable.rawset(String.valueOf(entry.getKey()), wrapValue(engine, entry.getValue()));
        }
        return mapTable;
    }

    private static ILuaValue wrapArray(ILuaEngine engine, int length,
            IntFunction<ILuaValue> reader) {
        ILuaTable table = engine.createTable();
        for (int i = 0; i < length; i++) {
            table.rawset(i + 1, reader.apply(i));
        }
        return table;
    }

    /** Recursively converts a Lua table/value to a Java Map (NbtCodec shape). */
    @NotNull
    static Map<String, Object> toJavaMap(@NotNull ILuaTable table) {
        Map<String, Object> map = new ConcurrentHashMap<>();
        for (Map.Entry<ILuaValue, ILuaValue> entry : table.asMap().entrySet()) {
            map.put(String.valueOf(entry.getKey().toJavaObject()), toJavaValue(entry.getValue()));
        }
        return map;
    }

    static Object toJavaValue(ILuaValue value) {
        if (value.isTable()) {
            return toJavaTableValue(value.asTable());
        }
        Object raw = value.toJavaObject();
        if (raw instanceof String || raw instanceof Boolean || raw instanceof Number) {
            return raw;
        }
        if (value.isNil()) {
            return null;
        }
        return raw;
    }

    /**
     * Lua tables come in two shapes that must map to different NBT forms:
     * array-like tables (integer keys 1..n, e.g. NBT lists such as {@code Items})
     * become {@code List}s, everything else becomes a {@code Map}.
     */
    private static Object toJavaTableValue(ILuaTable table) {
        Map<ILuaValue, ILuaValue> entries = table.asMap();
        if (isDenseArray(entries)) {
            Object[] ordered = new Object[entries.size()];
            for (Map.Entry<ILuaValue, ILuaValue> entry : entries.entrySet()) {
                int index = ((Number) entry.getKey().toJavaObject()).intValue();
                ordered[index - 1] = toJavaValue(entry.getValue());
            }
            List<Object> list = new ArrayList<>(ordered.length);
            list.addAll(Arrays.asList(ordered));
            return list;
        }
        return toJavaMap(table);
    }

    /** True only for keys exactly 1..entries.size() (sparse/mixed tables stay maps). */
    private static boolean isDenseArray(Map<ILuaValue, ILuaValue> entries) {
        int size = entries.size();
        if (size == 0) {
            return false;
        }
        boolean[] seen = new boolean[size + 1];
        for (ILuaValue key : entries.keySet()) {
            if (!(key.toJavaObject() instanceof Number num)) {
                return false;
            }
            double value = num.doubleValue();
            int index = num.intValue();
            if (value != index || index < 1 || index > size || seen[index]) {
                return false;
            }
            seen[index] = true;
        }
        return true;
    }
}

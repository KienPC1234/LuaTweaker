package com.luatweaker.content;

import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;

import java.util.ArrayList;
import java.util.List;

/** Reads a single tag value string or a 1-based Lua table of tag value strings. */
final class ContentTagValues {

    private ContentTagValues() {
    }

    static List<String> read(ILuaValue valArg) {
        if (isMissing(valArg)) {
            throw new IllegalArgumentException("datapack:addTag requires a non-empty string or table of values");
        }
        if (!valArg.isTable()) {
            return List.of(requireString(valArg));
        }
        return readTable(valArg.asTable());
    }

    private static List<String> readTable(ILuaTable table) {
        int length = table.length();
        if (length == 0) {
            throw new IllegalArgumentException("datapack:addTag requires at least one tag value");
        }
        List<String> values = new ArrayList<>(length);
        for (int index = 1; index <= length; index++) {
            values.add(requireString(table.rawget(index)));
        }
        return values;
    }

    private static String requireString(ILuaValue value) {
        if (value == null || value.isNil() || !value.isString()) {
            throw new IllegalArgumentException("datapack:addTag values must be strings");
        }
        return value.asString();
    }

    private static boolean isMissing(ILuaValue value) {
        return value == null || value.isNil();
    }
}

package com.luatweaker.interaction;

import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

/**
 * Parses double-precision {@code (x, y, z)} coordinates and trailing numeric arguments for Lua bindings.
 */
final class DoubleCoordsReader {

    record DoubleCoords(String dimension, double x, double y, double z, int cursor) {}

    private DoubleCoordsReader() {
    }

    static double optDouble(ILuaValue[] args, int index, double fallback) {
        return index < args.length && args[index].isNumber() ? args[index].asDouble() : fallback;
    }

    static DoubleCoords read(ILuaValue[] args, String call) {
        int off = LuaBinder.getOffset(args);
        String dim = InteractionBindingSupport.DEFAULT_DIMENSION;
        if (InteractionBindingSupport.hasMinArgs(args, off, 2) && args[off].toJavaObject() instanceof String) {
            dim = args[off++].asString();
        }
        if (InteractionBindingSupport.hasMinArgs(args, off, 1) && args[off] != null && args[off].isTable()) {
            DoubleCoords fromTable = readFromTable(args[off].asTable(), dim, off + 1);
            if (fromTable != null) {
                return fromTable;
            }
        }
        if (hasThreeNumbers(args, off)) {
            return new DoubleCoords(dim, args[off].asDouble(), args[off + 1].asDouble(),
                    args[off + 2].asDouble(), off + 3);
        }
        InteractionBindingSupport.warn(call + " requires (x, y, z) coordinates");
        return null;
    }

    private static boolean hasThreeNumbers(ILuaValue[] args, int off) {
        return InteractionBindingSupport.hasMinArgs(args, off, 3)
                && args[off].isNumber() && args[off + 1].isNumber() && args[off + 2].isNumber();
    }

    private static DoubleCoords readFromTable(ILuaTable table, String defaultDim, int nextCursor) {
        ILuaValue dimVal = firstKey(table, InteractionBindingSupport.KEY_DIMENSION,
                InteractionBindingSupport.KEY_DIMENSION_UPPER);
        String dim = (dimVal != null && !dimVal.isNil()) ? dimVal.asString() : defaultDim;
        ILuaValue xv = firstKey(table, InteractionBindingSupport.KEY_X, InteractionBindingSupport.KEY_X_LOWER);
        ILuaValue yv = firstKey(table, InteractionBindingSupport.KEY_Y, InteractionBindingSupport.KEY_Y_LOWER);
        ILuaValue zv = firstKey(table, InteractionBindingSupport.KEY_Z, InteractionBindingSupport.KEY_Z_LOWER);
        if (xv != null && yv != null && zv != null && xv.isNumber() && yv.isNumber() && zv.isNumber()) {
            return new DoubleCoords(dim, xv.asDouble(), yv.asDouble(), zv.asDouble(), nextCursor);
        }
        return null;
    }

    private static ILuaValue firstKey(ILuaTable table, String primary, String fallback) {
        ILuaValue value = table.rawget(primary);
        return (value != null && !value.isNil()) ? value : table.rawget(fallback);
    }
}

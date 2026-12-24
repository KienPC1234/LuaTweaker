package com.luatweaker.core.bind;

import org.jetbrains.annotations.NotNull;
import org.luava.runtime.LuaFunction;
import org.luava.runtime.LuaString;
import org.luava.runtime.LuaTable;
import org.luava.runtime.LuaUserdata;
import org.luava.runtime.LuaValue;

/** Per-userdata cache of wrapped proxy method functions stored in user value slot 1. */
final class ProxyMethodCache {

    private static final int CACHE_SLOT = 1;

    private ProxyMethodCache() {
    }

    static @NotNull LuaValue function(@NotNull LuaUserdata owner, @NotNull Object instance,
                                      @NotNull String methodName) {
        LuaTable cache = cache(owner);
        LuaValue key = LuaString.interned(methodName);
        LuaValue cached = cache.rawget(key);
        if (!cached.isNil()) {
            return cached;
        }
        LuaFunction function = DynamicJavaProxy.wrapMethod(instance, methodName);
        cache.rawset(key, function);
        return function;
    }

    private static @NotNull LuaTable cache(@NotNull LuaUserdata owner) {
        LuaValue cached = owner.getUserValue(CACHE_SLOT);
        if (cached instanceof LuaTable table) {
            return table;
        }
        LuaTable table = new LuaTable();
        owner.setUserValue(CACHE_SLOT, table);
        return table;
    }
}

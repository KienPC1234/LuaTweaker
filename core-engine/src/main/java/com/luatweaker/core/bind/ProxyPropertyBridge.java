package com.luatweaker.core.bind;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaNil;
import org.luava.runtime.LuaUserdata;
import org.luava.runtime.LuaValue;

import java.lang.reflect.Method;

/**
 * Shared {@code __index}/{@code __newindex} handlers for {@link DynamicJavaProxy}.
 *
 * <p>Handlers derive the receiver from the userdata argument, consult the cached
 * per-class target resolver, and delegate invocation to {@link ProxyInvoker}.</p>
 */
final class ProxyPropertyBridge {

    private static final int MIN_INDEX_ARGS = 2;
    private static final int MIN_NEWINDEX_ARGS = 3;

    private ProxyPropertyBridge() {}

    static @Nullable LuaValue index(@NotNull LuaValue... args) {
        if (args.length < MIN_INDEX_ARGS || args[1] == null || args[1].isNil()) {
            return LuaNil.NIL;
        }
        LuaUserdata owner = args[0] instanceof LuaUserdata userdata ? userdata : null;
        Object instance = owner != null ? owner.getJavaInstance() : null;
        if (instance == null || JavaMethodResolver.isClassBlocked(null, instance.getClass())) {
            return LuaNil.NIL;
        }
        String key = args[1].toLuaString();
        return key.isEmpty() ? LuaNil.NIL : dispatchTarget(owner, instance, key);
    }

    private static @NotNull LuaValue dispatchTarget(@NotNull LuaUserdata owner, @NotNull Object instance,
                                                    @NotNull String key) {
        ProxyTargetResolver.Target target = ProxyTargetResolver.resolveCached(instance.getClass(), key);
        if (target == null) {
            return LuaNil.NIL;
        }
        if (target.kind() == ProxyTargetResolver.TargetKind.METHOD) {
            return ProxyMethodCache.function(owner, instance, target.methodName());
        }
        Method getter = target.method();
        return getter != null ? ProxyInvoker.invokeGetter(getter, instance, key) : LuaNil.NIL;
    }

    static @Nullable LuaValue newIndex(@NotNull LuaValue... args) {
        if (args.length < MIN_NEWINDEX_ARGS || args[1] == null || args[1].isNil()) {
            return LuaNil.NIL;
        }
        LuaUserdata owner = args[0] instanceof LuaUserdata userdata ? userdata : null;
        Object instance = owner != null ? owner.getJavaInstance() : null;
        if (instance == null || JavaMethodResolver.isClassBlocked(null, instance.getClass())) {
            return LuaNil.NIL;
        }
        String key = args[1].toLuaString();
        if (!key.isEmpty()) {
            ProxyPropertySetter.assign(instance.getClass(), instance, key, args[2]);
        }
        return LuaNil.NIL;
    }
}

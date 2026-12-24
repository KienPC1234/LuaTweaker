package com.luatweaker.core.bind;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaException;
import org.luava.runtime.LuaNil;
import org.luava.runtime.LuaValue;

import java.lang.reflect.Method;
import java.util.Locale;

/** Setter invocation behind {@link ProxyPropertyBridge}'s {@code __newindex} handler. */
final class ProxyPropertySetter {

    private ProxyPropertySetter() {
    }

    static void assign(@NotNull Class<?> clazz, @NotNull Object javaObject,
                       @NotNull String key, @Nullable LuaValue value) {
        String capitalized = key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1);
        Method setter = JavaMethodResolver.selectMethod(clazz, "set" + capitalized, value);
        if (setter == null) {
            // Fail loudly: a silent no-op made `entity.Owner = x` disappear with no trace.
            throw new LuaException("No Java setter for property '" + key + "' on "
                    + clazz.getSimpleName());
        }
        Class<?> paramType = setter.getParameterTypes()[0];
        if ((value == null || value.isNil()) && paramType.isPrimitive()) {
            throw new LuaException("Cannot assign nil to primitive property '" + key + "' on "
                    + clazz.getSimpleName());
        }
        LuaValue argument = value == null ? LuaNil.NIL : value;
        ProxyInvoker.invokeJava(javaObject, setter, new LuaValue[]{ argument }, "setter for " + key);
    }
}

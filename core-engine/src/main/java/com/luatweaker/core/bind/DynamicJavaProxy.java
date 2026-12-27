package com.luatweaker.core.bind;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.core.vm.LuavaValues;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaException;
import org.luava.runtime.LuaFunction;
import org.luava.runtime.LuaNil;
import org.luava.runtime.LuaString;
import org.luava.runtime.LuaTable;
import org.luava.runtime.LuaUserdata;
import org.luava.runtime.LuaValue;

import java.lang.reflect.Method;

/**
 * Universal Proxy for Java Objects in LuaTweaker.
 * Intercepts property accesses (e.g. {@code event.amount}) and maps them to Java getters
 * ({@code event.getAmount()}), and assignments ({@code event.canceled = true}) to Java setters
 * ({@code event.setCanceled(true)}). Method names resolve exact matches first, then score
 * overloads by argument compatibility.
 *
 * <p>All proxies share one immutable metatable: handlers derive the receiver from the
 * userdata argument, resolve access through cached per-class targets, invoke through
 * cached generic {@code MethodHandle}s, and keep wrapped method functions in the
 * userdata user-value slot instead of rebuilding a metatable/closure per wrap.</p>
 */
public final class DynamicJavaProxy {

    private static final LuaTable PROXY_METATABLE = buildMetatable();

    private DynamicJavaProxy() {}

    private static @NotNull LuaTable buildMetatable() {
        LuaTable metatable = new LuaTable();
        metatable.rawset(LuaValue.Meta.INDEX, LuaFunction.of(ProxyPropertyBridge::index));
        metatable.rawset(LuaValue.Meta.NEWINDEX, LuaFunction.of(ProxyPropertyBridge::newIndex));
        return metatable;
    }

    /**
     * Creates a dynamic bridge userdata backed by luava. Property reads are translated to
     * getters ({@code Health -> getHealth()}, {@code isAlive -> isAlive()}), writes to setters,
     * and exact method names become invokable luava functions. Reflection is blocked by the
     * project package blacklist plus the active luava {@code JavaAccessPolicy}.
     *
     * @param javaObject object to expose, must not be {@code null}
     * @return userdata with the shared proxy metatable
     */
    public static @NotNull LuaUserdata createLuava(@NotNull Object javaObject) {
        LuaUserdata userdata = new LuaUserdata(javaObject);
        userdata.setMetatable(PROXY_METATABLE);
        return userdata;
    }

    private static boolean isSelfArgument(@Nullable LuaValue arg, @NotNull Object instance) {
        if (arg instanceof LuaUserdata userdata) {
            return userdata.getJavaInstance() == instance;
        }
        if (arg instanceof LuaTable table) {
            LuaValue entityVal = table.rawget(LuaString.interned("__entity"));
            return entityVal instanceof LuaUserdata userdata
                    && matchesInstance(userdata.getJavaInstance(), instance);
        }
        return false;
    }

    private static boolean matchesInstance(@Nullable Object javaObj, @NotNull Object instance) {
        return javaObj == instance
                || (javaObj instanceof IEntity entity
                && entity.getRawEntity() == instance);
    }

    static @NotNull LuaFunction wrapMethod(@NotNull Object instance, @NotNull String methodName) {
        return LuaFunction.of(args -> {
            LuaValue[] luaArgs = stripSelfArgument(args, instance);
            Method method = JavaMethodResolver.selectMethod(instance.getClass(), methodName, luaArgs);
            if (method == null) {
                throw new LuaException("No matching Java overload for method " + methodName + " with "
                        + luaArgs.length + " argument(s)");
            }
            Object result = ProxyInvoker.invokeJava(instance, method, luaArgs, "Java method " + methodName);
            return wrapResultLuava(result);
        });
    }

    private static @NotNull LuaValue[] stripSelfArgument(@NotNull LuaValue[] args, @NotNull Object instance) {
        int luaArgIndex = 0;
        if (args.length >= 1 && isSelfArgument(args[0], instance)) {
            luaArgIndex = 1; // Skip self on colon calls.
        }
        int luaArgCount = args.length - luaArgIndex;
        LuaValue[] luaArgs = new LuaValue[luaArgCount];
        System.arraycopy(args, luaArgIndex, luaArgs, 0, luaArgCount);
        return luaArgs;
    }

    /**
     * Converts a Java return value into a luava value.
     *
     * @param javaObject value to wrap, may be {@code null}
     * @return the equivalent luava value; complex objects become dynamic proxies
     */
    public static @NotNull LuaValue wrapResultLuava(@Nullable Object javaObject) {
        if (javaObject == null) {
            return LuaNil.NIL;
        }
        if (javaObject instanceof String text) {
            return LuaValue.valueOf(text);
        }
        if (javaObject instanceof Number number) {
            return LuavaValues.wrapNumber(number);
        }
        if (javaObject instanceof Boolean flag) {
            return LuaValue.valueOf(flag);
        }
        if (javaObject instanceof LuaValue luavaValue) {
            return luavaValue;
        }
        // Complex objects (including foreign ILuaValue implementations) stay usable
        // through the dynamic bridge instead of throwing a ClassCastException.
        return createLuava(javaObject);
    }
}

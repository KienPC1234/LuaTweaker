package com.luatweaker.core.bind;

import com.luatweaker.core.vm.LuaInvocationGuard;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaException;
import org.luava.runtime.LuaFunction;
import org.luava.runtime.LuaNil;
import org.luava.runtime.LuaValue;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.Function;

/** MethodHandle-first invocation engine behind the dynamic Java proxy. */
final class ProxyInvoker {

    private static final LuaValue[] EMPTY_LUA_VALUES = new LuaValue[0];

    private ProxyInvoker() {
    }

    static @Nullable Object invokeJava(@NotNull Object instance, @NotNull Method method,
                                       @NotNull LuaValue[] luaArgs, @NotNull String action) {
        MethodHandle handle = JavaMethodHandles.handleFor(method);
        if (handle == null) {
            return invokeReflectively(instance, method, luaArgs, action);
        }
        Function<Throwable, RuntimeException> mapper = failure -> invocationFailure(action, failure);
        Class<?>[] paramTypes = method.getParameterTypes();
        return switch (paramTypes.length) {
            case 0 -> LuaInvocationGuard.callHandle1(handle, instance, mapper);
            case 1 -> LuaInvocationGuard.callHandle2(handle, instance,
                    LuaCoercion.coerceLuaToJava(luaArgs[0], paramTypes[0]), mapper);
            case 2 -> LuaInvocationGuard.callHandle3(handle, instance,
                    LuaCoercion.coerceLuaToJava(luaArgs[0], paramTypes[0]),
                    LuaCoercion.coerceLuaToJava(luaArgs[1], paramTypes[1]), mapper);
            case 3 -> LuaInvocationGuard.callHandle4(handle, instance,
                    LuaCoercion.coerceLuaToJava(luaArgs[0], paramTypes[0]),
                    LuaCoercion.coerceLuaToJava(luaArgs[1], paramTypes[1]),
                    LuaCoercion.coerceLuaToJava(luaArgs[2], paramTypes[2]), mapper);
            default -> invokeLongHandle(handle, instance, method, luaArgs, mapper);
        };
    }

    private static @Nullable Object invokeLongHandle(@NotNull MethodHandle handle, @NotNull Object instance,
                                                     @NotNull Method method, @NotNull LuaValue[] luaArgs,
                                                     @NotNull Function<Throwable, RuntimeException> mapper) {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[] allArgs = new Object[paramTypes.length + 1];
        allArgs[0] = instance;
        for (int i = 0; i < paramTypes.length; i++) {
            allArgs[i + 1] = LuaCoercion.coerceLuaToJava(luaArgs[i], paramTypes[i]);
        }
        return LuaInvocationGuard.callHandleN(handle, allArgs, mapper);
    }

    private static @Nullable Object invokeReflectively(@NotNull Object instance, @NotNull Method method,
                                                       @NotNull LuaValue[] luaArgs, @NotNull String action) {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[] javaArgs = new Object[paramTypes.length];
        for (int i = 0; i < paramTypes.length; i++) {
            javaArgs[i] = LuaCoercion.coerceLuaToJava(luaArgs[i], paramTypes[i]);
        }
        try {
            return method.invoke(instance, javaArgs);
        } catch (ReflectiveOperationException | IllegalArgumentException e) {
            throw invocationFailure(action, e);
        }
    }

    /** Unwraps reflection wrappers for the message while preserving the original exception. */
    static @NotNull LuaException invocationFailure(@NotNull String action, @NotNull Throwable failure) {
        Throwable cause = failure instanceof InvocationTargetException wrapped && wrapped.getCause() != null
                ? wrapped.getCause() : failure;
        String detail = cause.getMessage() != null ? cause.getMessage() : cause.toString();
        // Pass the original exception so its stack trace is preserved in the cause chain.
        return LuaFunction.hostError("Error invoking " + action + ": " + detail, failure);
    }

    static @NotNull LuaValue invokeGetter(@NotNull Method getter, @NotNull Object instance,
                                         @NotNull String key) {
        Object result = invokeJava(instance, getter, EMPTY_LUA_VALUES, "getter for " + key);
        return result == null ? LuaNil.NIL : DynamicJavaProxy.wrapResultLuava(result);
    }
}

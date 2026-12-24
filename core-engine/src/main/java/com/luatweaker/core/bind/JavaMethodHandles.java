package com.luatweaker.core.bind;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaUserdata;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Cached generic receiver-first MethodHandles for proxy methods; empty means reflection fallback. */
final class JavaMethodHandles {

    private static final Map<Method, Optional<MethodHandle>> HANDLES = new ConcurrentHashMap<>();

    private JavaMethodHandles() {
    }

    static @Nullable MethodHandle handleFor(@NotNull Method method) {
        return HANDLES.computeIfAbsent(method, JavaMethodHandles::resolveHandle).orElse(null);
    }

    private static Optional<MethodHandle> resolveHandle(Method method) {
        try {
            Method accessible = LuaUserdata.resolveAccessibleMethod(method);
            if (accessible != null) {
                MethodHandle raw = MethodHandles.publicLookup().unreflect(accessible);
                return Optional.of(adaptHandle(raw, accessible.getParameterCount()));
            }
        } catch (IllegalAccessException | SecurityException e) {
            return resolveAccessibleHandle(method, e);
        }
        return resolveAccessibleHandle(method, null);
    }

    private static Optional<MethodHandle> resolveAccessibleHandle(Method method, @Nullable Exception firstFailure) {
        try {
            if (method.trySetAccessible()) {
                MethodHandle raw = MethodHandles.lookup().unreflect(method);
                return Optional.of(adaptHandle(raw, method.getParameterCount()));
            }
        } catch (IllegalAccessException | SecurityException | ClassCastException e) {
            logFallback(method, e);
            return Optional.empty();
        }
        logFallback(method, firstFailure);
        return Optional.empty();
    }

    private static void logFallback(Method method, @Nullable Exception failure) {
        String detail = failure != null && failure.getMessage() != null
                ? failure.getMessage() : "method not accessible through a handle";
        AsyncFileLogger.get().warn(LogStage.SYSTEM,
                "DynamicJavaProxy: reflective fallback for " + method.getDeclaringClass().getName()
                        + "." + method.getName() + ": " + detail);
    }

    private static @NotNull MethodHandle adaptHandle(@NotNull MethodHandle raw, int parameterCount) {
        return MethodHandles.explicitCastArguments(raw, MethodType.genericMethodType(parameterCount + 1));
    }
}

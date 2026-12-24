package com.luatweaker.core.bind;

import com.luatweaker.core.bind.LuaBindPlan.BoundMethod;
import com.luatweaker.core.vm.LuaInvocationGuard;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.Function;

/** MethodHandle-first invocation of bound interface methods on the direct luava path. */
final class LuavaInvocationBridge {

    private LuavaInvocationBridge() {
    }

    static @Nullable Object invokeTarget(@NotNull BoundMethod bound, @NotNull Object target,
                                         @NotNull Object... callArgs) {
        Method method = bound.method();
        MethodHandle handle = bound.handle();
        if (handle == null) {
            return invokeReflectively(method, target, callArgs);
        }
        Function<Throwable, RuntimeException> mapper = failure -> bindingFailure(method.getName(), failure);
        return switch (callArgs.length) {
            case 0 -> LuaInvocationGuard.callHandle1(handle, target, mapper);
            case 1 -> LuaInvocationGuard.callHandle2(handle, target, callArgs[0], mapper);
            case 2 -> LuaInvocationGuard.callHandle3(handle, target, callArgs[0], callArgs[1], mapper);
            case 3 -> LuaInvocationGuard.callHandle4(handle, target,
                    callArgs[0], callArgs[1], callArgs[2], mapper);
            default -> invokeLongHandle(handle, target, callArgs, mapper);
        };
    }

    private static @Nullable Object invokeLongHandle(@NotNull MethodHandle handle, @NotNull Object target,
                                                     @NotNull Object[] callArgs,
                                                     @NotNull Function<Throwable, RuntimeException> mapper) {
        Object[] all = new Object[callArgs.length + 1];
        all[0] = target;
        System.arraycopy(callArgs, 0, all, 1, callArgs.length);
        return LuaInvocationGuard.callHandleN(handle, all, mapper);
    }

    private static @Nullable Object invokeReflectively(@NotNull Method method, @NotNull Object target,
                                                       @NotNull Object... callArgs) {
        try {
            return method.invoke(target, callArgs);
        } catch (InvocationTargetException | IllegalAccessException | IllegalArgumentException e) {
            throw bindingFailure(method.getName(), e);
        }
    }

    private static @NotNull IllegalStateException bindingFailure(@NotNull String methodName,
                                                                  @NotNull Throwable failure) {
        Throwable root = failure instanceof InvocationTargetException wrapped && wrapped.getCause() != null
                ? wrapped.getCause() : failure;
        String detail = root.getMessage() != null ? root.getMessage() : root.toString();
        return new IllegalStateException("Lua binding failed for " + methodName + ": " + detail, failure);
    }
}

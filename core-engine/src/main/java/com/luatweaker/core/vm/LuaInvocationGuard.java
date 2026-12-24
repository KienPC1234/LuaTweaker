package com.luatweaker.core.vm;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Single firewall around every Lua entry point.
 *
 * <p><b>Why the catch is deliberately broad:</b> a Lua script must never be able to
 * tear down the server or render thread. luava reports host-binding failures as
 * whatever the binding threw, and a runaway recursive script surfaces as
 * {@link StackOverflowError} - an {@link Error}, not an {@link Exception}. Narrowing
 * this to {@code Exception} would turn those script bugs into hard crashes, so the
 * breadth is intentional and lives in exactly one place instead of being copied into
 * every call site.</p>
 *
 * <p>Call sites keep their own recovery policy (record the error, return an empty
 * result, or rethrow a wrapped exception) through {@code onFailure}.</p>
 */
public final class LuaInvocationGuard {
    private LuaInvocationGuard() {}

    /** Body executed under the firewall; may return a value. */
    @FunctionalInterface
    interface GuardedBody<T> {
        @Nullable T run();
    }

    /**
     * Runs {@code body}; if anything escapes, hands the failure to {@code onFailure}
     * and returns {@code fallback}. {@code onFailure} may rethrow to convert the
     * failure into a domain exception.
     *
     * @param body      Lua operation to execute
     * @param fallback  value returned when the body fails and the handler returns
     * @param onFailure recovery policy, called with the escaping failure
     * @return the body result, or {@code fallback} after a handled failure
     */
    static <T> @Nullable T call(@NotNull GuardedBody<T> body, @Nullable T fallback,
                                @NotNull Consumer<Throwable> onFailure) {
        try {
            return body.run();
        } catch (Throwable failure) {
            onFailure.accept(failure);
            return fallback;
        }
    }

    /**
     * Invokes a one-argument adapted {@link MethodHandle} through the host firewall.
     *
     * <p>Arity-specialized entry points exist so the bridge path allocates no argument
     * array for the common 0-3 parameter Java methods (receiver included: total 1-4).
     * The single broad catch is the same host-boundary firewall as {@link #call}:
     * {@code MethodHandle.invoke*} declares {@code Throwable}, and a script-visible host
     * error must never escape as a raw checked or {@link Error} failure.</p>
     *
     * @param handle        adapted generic handle
     * @param failureMapper maps the escaping failure to the domain exception to throw
     * @return invocation result
     */
    public static @Nullable Object callHandle1(@NotNull MethodHandle handle, @Nullable Object arg0,
                                               @NotNull Function<Throwable, RuntimeException> failureMapper) {
        try {
            return handle.invoke(arg0);
        } catch (Throwable failure) {
            throw failureMapper.apply(failure);
        }
    }

    /** @see #callHandle1(MethodHandle, Object, Function) */
    public static @Nullable Object callHandle2(@NotNull MethodHandle handle, @Nullable Object arg0,
                                               @Nullable Object arg1,
                                               @NotNull Function<Throwable, RuntimeException> failureMapper) {
        try {
            return handle.invoke(arg0, arg1);
        } catch (Throwable failure) {
            throw failureMapper.apply(failure);
        }
    }

    /** @see #callHandle1(MethodHandle, Object, Function) */
    public static @Nullable Object callHandle3(@NotNull MethodHandle handle, @Nullable Object arg0,
                                               @Nullable Object arg1, @Nullable Object arg2,
                                               @NotNull Function<Throwable, RuntimeException> failureMapper) {
        try {
            return handle.invoke(arg0, arg1, arg2);
        } catch (Throwable failure) {
            throw failureMapper.apply(failure);
        }
    }

    /** @see #callHandle1(MethodHandle, Object, Function) */
    public static @Nullable Object callHandle4(@NotNull MethodHandle handle, @Nullable Object arg0,
                                               @Nullable Object arg1, @Nullable Object arg2,
                                               @Nullable Object arg3,
                                               @NotNull Function<Throwable, RuntimeException> failureMapper) {
        try {
            return handle.invoke(arg0, arg1, arg2, arg3);
        } catch (Throwable failure) {
            throw failureMapper.apply(failure);
        }
    }

    /**
     * Fallback for methods with more arguments than the arity-specialized entry points.
     *
     * @see #callHandle1(MethodHandle, Object, Function)
     */
    public static @Nullable Object callHandleN(@NotNull MethodHandle handle, @NotNull Object[] args,
                                               @NotNull Function<Throwable, RuntimeException> failureMapper) {
        try {
            return handle.invokeWithArguments(args);
        } catch (Throwable failure) {
            throw failureMapper.apply(failure);
        }
    }
}

package com.luatweaker.core.bind;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBindPlan.BoundMethod;
import com.luatweaker.core.vm.LuavaEngine;
import com.luatweaker.core.vm.LuavaLuaTable;
import com.luatweaker.core.vm.LuavaLuaValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luava.runtime.LuaFunction;
import org.luava.runtime.LuaNil;
import org.luava.runtime.LuaString;
import org.luava.runtime.LuaTable;
import org.luava.runtime.LuaValue;

import java.util.function.Function;

/**
 * Direct luava binding path for {@link LuaBinder}.
 *
 * <p>When the engine is luava-backed, bound methods are installed as native
 * luava {@link LuaFunction}s on the underlying table. Arguments are read as raw
 * {@link LuaValue}s, converted once, and invoked through a cached generic
 * {@code MethodHandle} without building a fresh SPI wrapper per call.</p>
 */
final class LuavaBindingFastPath {

    private LuavaBindingFastPath() {
    }

    /** Installs bound methods directly on a service table; false when not luava-backed. */
    static boolean bindTable(@NotNull ILuaEngine engine, @NotNull ILuaTable table,
                             @Nullable Object impl, @NotNull Class<?> api, boolean receiverAware) {
        if (!(engine instanceof LuavaEngine) || !(table instanceof LuavaLuaTable luavaTable)) {
            return false;
        }
        LuaTable rawTable = luavaTable.getLuavaTable();
        install(engine, rawTable, impl, api, receiverAware ? rawTable : null, null);
        return true;
    }

    /** Installs prototype methods that resolve the receiver per call; false when not luava-backed. */
    static boolean bindPrototype(@NotNull ILuaEngine engine, @NotNull ILuaTable prototype,
                                 @NotNull Class<?> api,
                                 @NotNull Function<ILuaValue, Object> receiverExtractor) {
        if (!(engine instanceof LuavaEngine) || !(prototype instanceof LuavaLuaTable luavaTable)) {
            return false;
        }
        install(engine, luavaTable.getLuavaTable(), null, api, null, receiverExtractor);
        return true;
    }

    private static void install(@NotNull ILuaEngine engine, @NotNull LuaTable table,
                                @Nullable Object impl, @NotNull Class<?> api,
                                @Nullable LuaTable receiver,
                                @Nullable Function<ILuaValue, Object> extractor) {
        for (BoundMethod bound : LuaBindPlan.forInterface(api)) {
            LuaFunction function = LuaFunction.of(args -> invokeBound(engine, impl, bound, receiver, extractor, args));
            table.rawset(LuaString.interned(bound.camelName()), function);
            if (!bound.pascalName().equals(bound.camelName())) {
                table.rawset(LuaString.interned(bound.pascalName()), function);
            }
        }
    }

    private static @NotNull LuaValue invokeBound(@NotNull ILuaEngine engine, @Nullable Object impl,
                                                 @NotNull BoundMethod bound, @Nullable LuaTable receiver,
                                                 @Nullable Function<ILuaValue, Object> extractor,
                                                 @NotNull LuaValue... args) {
        try {
            Object target = extractor == null ? impl : extractTarget(extractor, args);
            if (target == null) {
                return LuaNil.NIL;
            }
            int offset = resolveOffset(args, receiver, extractor != null);
            int paramCount = bound.paramTypes().length;
            Object[] callArgs = new Object[paramCount];
            for (int i = 0; i < paramCount; i++) {
                callArgs[i] = resolveArg(bound, i, args, offset);
            }
            Object result = LuavaInvocationBridge.invokeTarget(bound, target, callArgs);
            return LuavaResultBridge.convertResult(engine, bound.returnType(), result);
        } catch (IllegalArgumentException e) {
            String message = e.getMessage() != null ? e.getMessage() : e.toString();
            throw LuaFunction.hostError(message, e);
        }
    }

    private static @Nullable Object extractTarget(@NotNull Function<ILuaValue, Object> extractor,
                                                  @NotNull LuaValue... args) {
        ILuaValue first = args.length > 0 && args[0] != null
                ? LuavaLuaValue.wrap(args[0]) : LuavaLuaValue.NIL;
        return extractor.apply(first);
    }

    private static int resolveOffset(@NotNull LuaValue[] args, @Nullable LuaTable receiver, boolean prototype) {
        if (prototype || receiver == null) {
            return args.length > 0 && args[0] instanceof LuaTable ? 1 : 0;
        }
        return args.length > 0 && receiver.equals(args[0]) ? 1 : 0;
    }

    private static @Nullable Object resolveArg(@NotNull BoundMethod bound, int index,
                                               @NotNull LuaValue[] args, int offset) {
        int argIndex = offset + index;
        LuaValue raw = argIndex < args.length && args[argIndex] != null ? args[argIndex] : LuaNil.NIL;
        if (!raw.isNil()) {
            return LuavaArgBridge.convertArg(bound.paramTypes()[index], raw);
        }
        return LuaBindPlan.resolveDefault(bound, index);
    }
}

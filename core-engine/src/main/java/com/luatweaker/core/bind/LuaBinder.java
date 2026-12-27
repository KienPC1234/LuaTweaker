package com.luatweaker.core.bind;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaFunction;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBindPlan.BoundMethod;
import com.luatweaker.core.stub.StubCatalog;
import com.luatweaker.core.vm.NativeModuleResolver;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.function.Function;

/**
 * Generates Lua bindings from a plain Java interface, eliminating the
 * hand-written argument-parsing glue that used to be repeated per method.
 */
public final class LuaBinder {
    private LuaBinder() {}

    private static final Object[] EMPTY_CALL_ARGS = new Object[0];

    /** Converts a Java return value into an {@link ILuaValue} for a specific return type. */
    @FunctionalInterface
    public interface ValueConverter {
        ILuaValue toLua(ILuaEngine engine, Object value);
    }

    public static void registerReturnConverter(Class<?> type, ValueConverter converter) {
        LuaResultConverter.registerReturnConverter(type, converter);
    }

    /**
     * Binds the interface to a Lua table, registers it as a service and global,
     * and optionally under additional alias names.
     */
    public static ILuaTable bind(ILuaEngine engine, String name, Object impl, Class<?> api, String... aliases) {
        // Service tables know their own receiver, so a table passed as the first real
        // argument (e.g. Utils.WeightedRandom(map)) is not mistaken for a colon self.
        ILuaTable table = bindTable(engine, impl, api, true);
        engine.registerService(name, table);
        engine.getGlobalEnvironment().rawset(name, table);
        for (String alias : aliases) {
            engine.registerService(alias, table);
            engine.getGlobalEnvironment().rawset(alias, table);
        }
        StubCatalog.register(name, api);
        NativeModuleResolver.registerModule(name, aliases);
        return table;
    }

    /**
     * Standard helper to determine if the first argument is a table (the self parameter).
     */
    public static int getOffset(ILuaValue... args) {
        return (args != null && args.length > 0 && args[0] != null && args[0].isTable()) ? 1 : 0;
    }

    /** Binds the interface to a fresh Lua table without registering any service or global. */
    public static ILuaTable bindTable(ILuaEngine engine, Object impl, Class<?> api) {
        return bindTable(engine, impl, api, false);
    }

    private static ILuaTable bindTable(ILuaEngine engine, Object impl, Class<?> api, boolean receiverAware) {
        ILuaTable table = engine.createTable();
        if (LuavaBindingFastPath.bindTable(engine, table, impl, api, receiverAware)) {
            return table;
        }
        ILuaTable receiver = receiverAware ? table : null;

        for (BoundMethod bound : LuaBindPlan.forInterface(api)) {
            ILuaFunction fn = args -> invokeChecked(engine, impl, bound, receiver, args);
            registerBoundFunction(table, bound, fn);
        }
        return table;
    }

    /**
     * Binds an API interface once into a shared prototype table whose functions extract
     * the Java receiver dynamically from {@code args[0]} (the {@code self} table).
     */
    public static ILuaTable bindPrototype(ILuaEngine engine, Class<?> api,
                                          Function<ILuaValue, Object> receiverExtractor) {
        ILuaTable prototype = engine.createTable();
        if (LuavaBindingFastPath.bindPrototype(engine, prototype, api, receiverExtractor)) {
            return prototype;
        }

        for (BoundMethod bound : LuaBindPlan.forInterface(api)) {
            ILuaFunction fn = args -> {
                Object target = (args != null && args.length > 0 && args[0] != null)
                        ? receiverExtractor.apply(args[0])
                        : null;
                return invokeChecked(engine, target, bound, null, args);
            };
            registerBoundFunction(prototype, bound, fn);
        }
        return prototype;
    }

    private static void registerBoundFunction(ILuaTable table, BoundMethod bound, ILuaFunction fn) {
        table.rawset(bound.camelName(), fn);
        if (!bound.pascalName().equals(bound.camelName())) {
            table.rawset(bound.pascalName(), fn);
        }
    }

    private static ILuaValue invokeChecked(ILuaEngine engine, Object impl, BoundMethod bound,
                                           @Nullable ILuaTable receiver, ILuaValue... args) {
        try {
            return invoke(engine, impl, bound, receiver, args);
        } catch (InvocationTargetException e) {
            Throwable root = e.getCause() != null ? e.getCause() : e;
            String detail = root.getMessage() != null ? root.getMessage() : root.toString();
            throw new IllegalStateException("Lua binding failed for " + bound.method().getName() + ": " + detail, e);
        } catch (ReflectiveOperationException e) {
            String detail = e.getMessage() != null ? e.getMessage() : e.toString();
            throw new IllegalStateException("Lua binding failed for " + bound.method().getName() + ": " + detail, e);
        }
    }

    private static ILuaValue invoke(ILuaEngine engine, Object impl, BoundMethod bound,
                                    @Nullable ILuaTable receiver, ILuaValue... args)
            throws ReflectiveOperationException {
        if (impl == null) {
            return engine.nilValue();
        }
        Class<?>[] paramTypes = bound.paramTypes();
        if (paramTypes.length == 0) {
            Object result = bound.method().invoke(impl, EMPTY_CALL_ARGS);
            return LuaResultConverter.toLua(engine, bound.returnType(), result);
        }
        int off = resolveOffset(args, receiver);
        Object[] callArgs = new Object[paramTypes.length];
        for (int i = 0; i < paramTypes.length; i++) {
            callArgs[i] = resolveArg(bound, i, args, off);
        }

        Object result = bound.method().invoke(impl, callArgs);
        return LuaResultConverter.toLua(engine, bound.returnType(), result);
    }

    /**
     * Service methods bound with {@link #bind} identify a colon call by the bound table
     * itself, so a table-valued first argument passed with dot syntax stays argument 1.
     * Unbound method tables keep the legacy first-table-is-self heuristic.
     */
    private static int resolveOffset(@Nullable ILuaValue[] args, @Nullable ILuaTable receiver) {
        if (receiver == null) {
            return getOffset(args);
        }
        if (args != null && args.length > 0 && args[0] != null && args[0].equals(receiver)) {
            return 1;
        }
        return 0;
    }

    private static Object resolveArg(BoundMethod bound, int index, ILuaValue[] args, int offset) {
        int argIndex = offset + index;
        if (argIndex < args.length && args[argIndex] != null && !args[argIndex].isNil()) {
            return LuaArgConverter.convertArg(bound.paramTypes()[index], args[argIndex]);
        }
        return LuaBindPlan.resolveDefault(bound, index);
    }
}

package com.luatweaker.core.service;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LuaServiceRegistry {
    private LuaServiceRegistry() {}

    private static final Map<String, Object> SERVICES = new ConcurrentHashMap<>();

    public static void register(String name, Object service) {
        SERVICES.put(name, service);
        LuaTweakerLog.get().info(
            LogStage.SYSTEM,
            "[LuaServiceRegistry] Registered service '" + name + "' -> Instance@" + System.identityHashCode(service)
        );
    }

    public static Object get(String name) {
        return SERVICES.get(name);
    }

    public static int size() {
        return SERVICES.size();
    }

    public static void clear() {
        LuaTweakerLog.get().info(
            LogStage.SYSTEM,
            "[LuaServiceRegistry] Cleared all registered services."
        );
        SERVICES.clear();
    }
}

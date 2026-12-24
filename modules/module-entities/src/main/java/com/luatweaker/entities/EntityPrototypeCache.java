package com.luatweaker.entities;

import com.luatweaker.api.vm.ILuaEngine;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

/**
 * Per-engine entity/player prototype metatable cache.
 *
 * <p>Weak keys alone do not release engines because the metatable closures capture the
 * engine strongly; the WeakReference values break that cycle. A ReentrantLock guards the
 * lookup so the map stays consistent without a synchronized statement.</p>
 */
final class EntityPrototypeCache {

    private static final ReentrantLock LOCK = new ReentrantLock();
    private static final Map<ILuaEngine, WeakReference<EntitiesLuaBinding.PrototypeMetatables>> CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private EntityPrototypeCache() {
    }

    static EntitiesLuaBinding.PrototypeMetatables get(
            ILuaEngine engine, Function<ILuaEngine, EntitiesLuaBinding.PrototypeMetatables> factory) {
        LOCK.lock();
        try {
            WeakReference<EntitiesLuaBinding.PrototypeMetatables> ref = CACHE.get(engine);
            EntitiesLuaBinding.PrototypeMetatables existing = ref != null ? ref.get() : null;
            if (existing != null) {
                return existing;
            }
            EntitiesLuaBinding.PrototypeMetatables built = factory.apply(engine);
            CACHE.put(engine, new WeakReference<>(built));
            return built;
        } finally {
            LOCK.unlock();
        }
    }
}

package com.luatweaker.storage;

import com.luatweaker.api.storage.IRobloxStorageService;
import com.luatweaker.api.vm.ILuaEngine;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * World-scoped store: memory-first concurrent map with debounced disk flush.
 */
final class WorldDataStore implements IRobloxStorageService.IDataStore {

    private final ILuaEngine engine;
    private final Map<String, Object> worldStore;
    private final AtomicBoolean worldDirty;
    private final Runnable scheduleFlush;
    private final Runnable flushNow;

    WorldDataStore(ILuaEngine engine, Map<String, Object> worldStore,
                   AtomicBoolean worldDirty, Runnable scheduleFlush, Runnable flushNow) {
        this.engine = engine;
        this.worldStore = worldStore;
        this.worldDirty = worldDirty;
        this.scheduleFlush = scheduleFlush;
        this.flushNow = flushNow;
    }

    @Override
    public Object GetAsync(String key) {
        return StorageBsonCodec.convertToJavaObject(engine, worldStore.get(key));
    }

    @Override
    public void SetAsync(String key, Object value) {
        Object stored = value == null ? null : StorageValueCodec.toStorableValue(key, value);
        if (stored == null) {
            worldStore.remove(key);
        } else {
            worldStore.put(key, stored);
        }
        worldDirty.set(true);
        scheduleFlush.run();
    }

    @Override
    public boolean RemoveAsync(String key) {
        boolean existed = worldStore.remove(key) != null;
        if (existed) {
            worldDirty.set(true);
            scheduleFlush.run();
        }
        return existed;
    }

    @Override
    public List<String> GetKeys() {
        return StorageValueCodec.sortedKeys(worldStore.keySet());
    }

    @Override
    public double IncrementAsync(String key, double delta) {
        double[] updated = new double[1];
        worldStore.compute(key, (k, existing) -> {
            updated[0] = StorageValueCodec.requireNumber(k, existing) + delta;
            return updated[0];
        });
        worldDirty.set(true);
        scheduleFlush.run();
        return updated[0];
    }

    @Override
    public void Flush() {
        flushNow.run();
    }

    @Override
    public boolean HasKey(String key) {
        return worldStore.containsKey(key);
    }

    @Override
    public Object GetOrDefault(String key, Object defaultValue) {
        Object value = worldStore.get(key);
        return value != null ? StorageBsonCodec.convertToJavaObject(engine, value) : defaultValue;
    }

    @Override
    public boolean CompareAndSet(String key, Object expectedValue, Object newValue) {
        Object expected = expectedValue == null ? null : StorageValueCodec.toStorableValue(key, expectedValue);
        Object next = newValue == null ? null : StorageValueCodec.toStorableValue(key, newValue);
        boolean[] updated = new boolean[1];
        worldStore.compute(key, (k, existing) -> {
            if (Objects.equals(existing, expected)) {
                updated[0] = true;
                return next;
            }
            return existing;
        });
        if (updated[0]) {
            worldDirty.set(true);
            scheduleFlush.run();
        }
        return updated[0];
    }

    @Override
    public int Clear() {
        int removed = worldStore.size();
        if (removed > 0) {
            worldStore.clear();
            worldDirty.set(true);
            scheduleFlush.run();
        }
        return removed;
    }
}

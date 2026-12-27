package com.luatweaker.storage;

import com.luatweaker.api.storage.IRobloxStorageService;
import com.luatweaker.api.vm.ILuaEngine;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Session-scoped store: memory only, never touches disk.
 */
final class SessionDataStore implements IRobloxStorageService.IDataStore {

    private final ILuaEngine engine;
    private final Map<String, Object> sessionStore;

    SessionDataStore(ILuaEngine engine, Map<String, Object> sessionStore) {
        this.engine = engine;
        this.sessionStore = sessionStore;
    }

    @Override
    public Object GetAsync(String key) {
        return StorageBsonCodec.convertToJavaObject(engine, sessionStore.get(key));
    }

    @Override
    public void SetAsync(String key, Object value) {
        Object stored = value == null ? null : StorageValueCodec.toStorableValue(key, value);
        if (stored == null) {
            sessionStore.remove(key);
        } else {
            sessionStore.put(key, stored);
        }
    }

    @Override
    public boolean RemoveAsync(String key) {
        return sessionStore.remove(key) != null;
    }

    @Override
    public List<String> GetKeys() {
        return StorageValueCodec.sortedKeys(sessionStore.keySet());
    }

    @Override
    public double IncrementAsync(String key, double delta) {
        double[] updated = new double[1];
        sessionStore.compute(key, (k, existing) -> {
            updated[0] = StorageValueCodec.requireNumber(k, existing) + delta;
            return updated[0];
        });
        return updated[0];
    }

    @Override
    public void Flush() {
        // In-memory only; no disk I/O required.
    }

    @Override
    public boolean HasKey(String key) {
        return sessionStore.containsKey(key);
    }

    @Override
    public Object GetOrDefault(String key, Object defaultValue) {
        Object value = sessionStore.get(key);
        return value != null ? StorageBsonCodec.convertToJavaObject(engine, value) : defaultValue;
    }

    @Override
    public boolean CompareAndSet(String key, Object expectedValue, Object newValue) {
        Object expected = expectedValue == null ? null : StorageValueCodec.toStorableValue(key, expectedValue);
        Object next = newValue == null ? null : StorageValueCodec.toStorableValue(key, newValue);
        boolean[] updated = new boolean[1];
        sessionStore.compute(key, (k, existing) -> {
            if (Objects.equals(existing, expected)) {
                updated[0] = true;
                return next;
            }
            return existing;
        });
        return updated[0];
    }

    @Override
    public int Clear() {
        int removed = sessionStore.size();
        sessionStore.clear();
        return removed;
    }
}

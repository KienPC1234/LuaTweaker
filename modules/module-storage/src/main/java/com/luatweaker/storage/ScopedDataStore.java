package com.luatweaker.storage;

import com.luatweaker.api.storage.IRobloxStorageService;

import java.util.ArrayList;
import java.util.List;

/**
 * Namespace-prefixed view over any {@link IRobloxStorageService.IDataStore}.
 * Enables mod-id, dimension, and chunk scopes without duplicating storage backends.
 */
final class ScopedDataStore implements IRobloxStorageService.IDataStore {

    private final IRobloxStorageService.IDataStore delegate;
    private final String prefix;

    ScopedDataStore(IRobloxStorageService.IDataStore delegate, String scope) {
        if (scope == null || scope.isBlank()) {
            throw new IllegalArgumentException("Storage scope must not be blank");
        }
        this.delegate = delegate;
        this.prefix = scope + ":";
    }

    @Override
    public Object GetAsync(String key) {
        return delegate.GetAsync(prefix + key);
    }

    @Override
    public void SetAsync(String key, Object value) {
        delegate.SetAsync(prefix + key, value);
    }

    @Override
    public boolean RemoveAsync(String key) {
        return delegate.RemoveAsync(prefix + key);
    }

    @Override
    public List<String> GetKeys() {
        List<String> keys = new ArrayList<>();
        for (String key : delegate.GetKeys()) {
            if (key.startsWith(prefix)) {
                keys.add(key.substring(prefix.length()));
            }
        }
        return keys;
    }

    @Override
    public double IncrementAsync(String key, double delta) {
        return delegate.IncrementAsync(prefix + key, delta);
    }

    @Override
    public void Flush() {
        delegate.Flush();
    }

    @Override
    public boolean HasKey(String key) {
        return delegate.HasKey(prefix + key);
    }

    @Override
    public Object GetOrDefault(String key, Object defaultValue) {
        return delegate.GetOrDefault(prefix + key, defaultValue);
    }

    @Override
    public boolean CompareAndSet(String key, Object expectedValue, Object newValue) {
        return delegate.CompareAndSet(prefix + key, expectedValue, newValue);
    }

    @Override
    public int Clear() {
        int removed = 0;
        for (String key : delegate.GetKeys()) {
            if (key.startsWith(prefix) && delegate.RemoveAsync(key)) {
                removed++;
            }
        }
        return removed;
    }
}

package com.luatweaker.storage;

import com.luatweaker.api.storage.IRobloxStorageService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit tests for {@code HasKey}, {@code GetOrDefault}, {@code CompareAndSet}, and {@code Clear}. */
class StoragePrimitivesTest extends StorageTestSupport {

    private static final String KEY_STATE = "state";
    private static final String PLAYER_UUID = "00000000-0000-0000-0000-000000000001";

    @Test
    void worldStoreHasKeyAndGetOrDefault() {
        try (StorageServiceImpl service = newService()) {
            IRobloxStorageService.IDataStore world = service.GetWorldStorage();
            Object missing = world.GetOrDefault(KEY_STATE, "fallback");
            world.SetAsync(KEY_STATE, "ready");
            assertEquals(List.of("fallback", true), List.of(missing, world.HasKey(KEY_STATE)),
                    "GetOrDefault must return fallback when absent and HasKey must report true after write");
        }
    }

    @Test
    void worldStoreCompareAndSetUpdatesOnlyOnMatch() {
        try (StorageServiceImpl service = newService()) {
            IRobloxStorageService.IDataStore world = service.GetWorldStorage();
            world.SetAsync(KEY_STATE, "idle");
            boolean mismatch = world.CompareAndSet(KEY_STATE, "running", "done");
            boolean matched = world.CompareAndSet(KEY_STATE, "idle", "done");
            assertEquals(List.of(false, true), List.of(mismatch, matched),
                    "CAS must reject non-matching expectedValue and succeed on match");
        }
    }

    @Test
    void playerStoreCompareAndSetAndClear() {
        try (StorageServiceImpl service = newService()) {
            IRobloxStorageService.IDataStore player = service.GetPlayerStorage(PLAYER_UUID);
            boolean initialized = player.CompareAndSet(KEY_STATE, null, "init");
            player.SetAsync("extra", 42.0);
            int removed = player.Clear();
            assertEquals(List.of(true, 2), List.of(initialized, removed),
                    "CAS from null must initialize missing player key and Clear must return removed count");
        }
    }

    @Test
    void sessionStorePrimitivesWorkInMemory() {
        try (StorageServiceImpl service = newService()) {
            IRobloxStorageService.IDataStore session = service.GetSessionStorage();
            session.SetAsync("a", 1.0);
            session.SetAsync("b", 2.0);
            int removed = session.Clear();
            assertEquals(List.of(2, false), List.of(removed, session.HasKey("a")),
                    "session Clear must return removed count and drop all keys");
        }
    }

    @Test
    void scopedWorldStorageIsolatesKeysByNamespace() {
        try (StorageServiceImpl service = newService()) {
            IRobloxStorageService.IDataStore modA = service.GetScopedWorldStorage("mod_a");
            IRobloxStorageService.IDataStore modB = service.GetScopedWorldStorage("mod_b");
            modA.SetAsync(KEY_STATE, "alpha");
            modB.SetAsync(KEY_STATE, "beta");
            assertEquals(List.of("alpha", "beta", List.of(KEY_STATE)),
                    List.of(modA.GetAsync(KEY_STATE), modB.GetAsync(KEY_STATE), modA.GetKeys()),
                    "scoped stores must isolate keys and strip scope prefix from GetKeys");
        }
    }
}

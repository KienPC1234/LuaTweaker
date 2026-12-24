package com.luatweaker.storage;

import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Pins the documented persistent key-value shorthand ({@code Storage.Get}/{@code Storage.Set})
 * and the PascalCase/camelCase aliases on the storage service and its data stores.
 */
class StorageKeyValueBindingTest extends StorageTestSupport {

    private static final String KEY_PERSIST = "persist_key";

    private ILuaTable globals() {
        return engine.getGlobalEnvironment();
    }

    @Test
    void setAndGetSupportDotAndColonCalls() {
        try (StorageServiceImpl service = newService()) {
            StorageLuaBinding.registerBindings(engine, service);
            engine.executeStringOrThrow("""
                    Storage.Set('reward', true)
                    _dotValue = Storage.Get('reward')
                    Storage:Set('level', 7)
                    _colonValue = Storage:get('level')
                    _fallback = Storage.Get('missing', 'fallback')
                    _missingIsNil = Storage.Get('missing') == nil
                    """, "storage_key_value_calls");

            Assertions.assertAll("Storage.Get/Set must accept dot and colon calls",
                    () -> Assertions.assertTrue(globals().rawget("_dotValue").asBoolean(),
                            "Get must return the stored boolean"),
                    () -> Assertions.assertEquals(7.0, globals().rawget("_colonValue").asDouble(), 1e-9,
                            "colon call must write and read the same value"),
                    () -> Assertions.assertEquals("fallback", globals().rawget("_fallback").asString(),
                            "a missing key must return the supplied default"),
                    () -> Assertions.assertTrue(globals().rawget("_missingIsNil").asBoolean(),
                            "a missing key without a default must be nil"));
        }
    }

    @Test
    void setWritesPersistentWorldStorageAcrossReloads() {
        try (StorageServiceImpl first = newService()) {
            StorageLuaBinding.registerBindings(engine, first);
            engine.executeStringOrThrow(
                    "Storage.Set('" + KEY_PERSIST + "', 'value')",
                    "storage_persist_write");
        }

        try (StorageServiceImpl second = newService()) {
            StorageLuaBinding.registerBindings(engine, second);
            engine.executeStringOrThrow(
                    "_persisted = Storage.Get('" + KEY_PERSIST + "')",
                    "storage_persist_read");
            ILuaValue persisted = globals().rawget("_persisted");
            String value = persisted != null && persisted.isString() ? persisted.asString() : null;
            Assertions.assertEquals("value", value,
                    "Storage.Set must persist through the world store and survive a reload");
        }
    }

    @Test
    void settingNilRemovesTheKey() {
        try (StorageServiceImpl service = newService()) {
            StorageLuaBinding.registerBindings(engine, service);
            engine.executeStringOrThrow("""
                    Storage.Set('temp', 5)
                    Storage.Set('temp', nil)
                    _removedDefault = Storage.Get('temp', 'gone')
                    """, "storage_key_value_nil_remove");
            Assertions.assertEquals("gone", globals().rawget("_removedDefault").asString(),
                    "setting a key to nil must remove it from storage");
        }
    }

    @Test
    void lowercaseAliasUsesTheSameStorageService() {
        try (StorageServiceImpl service = newService()) {
            StorageLuaBinding.registerBindings(engine, service);
            engine.executeStringOrThrow("""
                    storage.set('legacy_key', 'legacy_value')
                    _legacyValue = Storage.Get('legacy_key')
                    """, "storage_lowercase_alias");

            Assertions.assertEquals("legacy_value", globals().rawget("_legacyValue").asString(),
                    "lowercase storage must resolve to the same table as Storage");
        }
    }

    @Test
    void unsupportedValuesFailLoudly() {
        try (StorageServiceImpl service = newService()) {
            StorageLuaBinding.registerBindings(engine, service);
            engine.executeStringOrThrow("""
                    _writeAccepted = pcall(function() Storage.Set('bad', function() end) end)
                    """, "storage_key_value_reject");
            Assertions.assertFalse(globals().rawget("_writeAccepted").asBoolean(),
                    "a Lua function must be rejected as a storable value");
        }
    }

    @Test
    void storageAndDataStoreExposeCamelCaseAliases() {
        try (StorageServiceImpl service = newService()) {
            StorageLuaBinding.registerBindings(engine, service);
            engine.executeStringOrThrow("""
                    local session = Storage:getSessionStorage()
                    session:setAsync('k', 2)
                    _sessionValue = session:getAsync('k')
                    _sessionKey = session:getKeys()[1]
                    local player = Storage:getPlayerStorage('uuid-alias')
                    player:setAsync('coins', 10)
                    _playerValue = player:getAsync('coins')
                    _worldAvailable = Storage.getWorldStorage() ~= nil
                    """, "storage_alias_calls");

            Assertions.assertAll("storage aliases must mirror the PascalCase methods",
                    () -> Assertions.assertEquals(2.0, globals().rawget("_sessionValue").asDouble(), 1e-9,
                            "getAsync must mirror GetAsync"),
                    () -> Assertions.assertEquals("k", globals().rawget("_sessionKey").asString(),
                            "getKeys must mirror GetKeys"),
                    () -> Assertions.assertEquals(10.0, globals().rawget("_playerValue").asDouble(), 1e-9,
                            "getPlayerStorage must return a working player store"),
                    () -> Assertions.assertTrue(globals().rawget("_worldAvailable").asBoolean(),
                            "getWorldStorage must mirror GetWorldStorage"));
        }
    }
}

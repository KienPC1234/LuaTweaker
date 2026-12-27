package com.luatweaker.api.storage;

import com.luatweaker.api.annotation.LuaDoc;
import com.luatweaker.api.doc.LuaDocFragments;

import java.util.List;

@LuaDoc(description = "Storage service for Roblox-style World, Player, and Session data stores.")
public interface IRobloxStorageService {

    String DATA_STORE_RETURN = "IDataStore";

    interface IDataStore {
        @LuaDoc(description = "Retrieves a stored value.", params = {LuaDocFragments.Common.KEY_STRING}, returnType = "any")
        Object GetAsync(String key);

        @LuaDoc(description = "Sets a value. Nil removes the key.", params = {LuaDocFragments.Common.KEY_STRING, "value: any"})
        void SetAsync(String key, Object value);

        @LuaDoc(
            description = "Removes a stored key and returns whether it existed.",
            params = {LuaDocFragments.Common.KEY_STRING},
            returnType = "boolean"
        )
        boolean RemoveAsync(String key);

        @LuaDoc(description = "Lists every stored key, sorted.", returnType = "table")
        List<String> GetKeys();

        @LuaDoc(
            description = "Atomically adds delta to a numeric value (missing key starts at 0) and returns the new value. Fails loudly when the stored value is not a number.",
            params = {LuaDocFragments.Common.KEY_STRING, "delta: number"},
            returnType = "number"
        )
        double IncrementAsync(String key, double delta);

        @LuaDoc(description = "Flushes any pending debounced writes in this store to disk synchronously.")
        default void Flush() {}

        @LuaDoc(
            description = "Returns true when key is present in this store.",
            params = {LuaDocFragments.Common.KEY_STRING},
            returnType = "boolean"
        )
        default boolean HasKey(String key) { return GetAsync(key) != null; }

        @LuaDoc(
            description = "Returns the stored value for key, or defaultValue when absent.",
            params = {LuaDocFragments.Common.KEY_STRING, "defaultValue: any"},
            returnType = "any"
        )
        default Object GetOrDefault(String key, Object defaultValue) {
            Object value = GetAsync(key);
            return value != null ? value : defaultValue;
        }

        @LuaDoc(
            description = "Atomically replaces key with newValue only if the current stored value equals expectedValue. Returns true when updated.",
            params = {LuaDocFragments.Common.KEY_STRING, "expectedValue: any", "newValue: any"},
            returnType = "boolean"
        )
        default boolean CompareAndSet(String key, Object expectedValue, Object newValue) { return false; }

        @LuaDoc(
            description = "Removes all keys from this store and returns how many were removed.",
            returnType = "integer"
        )
        default int Clear() { return 0; }
    }

    @LuaDoc(description = "Returns the World storage data store.", returnType = DATA_STORE_RETURN)
    IDataStore GetWorldStorage();

    @LuaDoc(description = "Returns the Player storage data store for a specific player.", params = {"playerUuid: string"}, returnType = DATA_STORE_RETURN)
    IDataStore GetPlayerStorage(String playerUuid);

    @LuaDoc(description = "Returns the Session in-memory storage data store.", returnType = DATA_STORE_RETURN)
    IDataStore GetSessionStorage();

    @LuaDoc(
        description = "Returns a namespace-prefixed view over World storage (e.g. mod_id, 'dim:overworld', 'chunk:overworld:0:0').",
        params = {"scope: string"},
        returnType = DATA_STORE_RETURN
    )
    default IDataStore GetScopedWorldStorage(String scope) { return GetWorldStorage(); }

    @LuaDoc(
        description = "Returns a namespace-prefixed view over one player's storage.",
        params = {"playerUuid: string", "scope: string"},
        returnType = DATA_STORE_RETURN
    )
    default IDataStore GetScopedPlayerStorage(String playerUuid, String scope) { return GetPlayerStorage(playerUuid); }

    @LuaDoc(description = "Flushes all pending debounced writes across all stores to disk synchronously.")
    default void Flush() {}
}

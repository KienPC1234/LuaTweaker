package com.luatweaker.storage;

import com.luatweaker.api.storage.IRobloxStorageService;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaFunction;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

import java.util.List;

public final class StorageLuaBinding {

    private static final int MIN_ONE_ARG = 1;
    private static final int MIN_TWO_ARGS = 2;

    private StorageLuaBinding() {}

    private static ILuaValue wrapDataStore(ILuaEngine engine, IRobloxStorageService.IDataStore store) {
        ILuaTable table = engine.createTable();
        table.rawset("GetAsync", args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_ONE_ARG) {
                return engine.nilValue();
            }
            return wrapStoredValue(engine, store.GetAsync(args[off].asString()));
        });
        table.rawset("SetAsync", args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_TWO_ARGS) {
                return engine.nilValue();
            }
            String key = args[off].asString();
            ILuaValue val = args[off + 1];
            store.SetAsync(key, val);
            return engine.nilValue();
        });
        table.rawset("RemoveAsync", args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_ONE_ARG) {
                return engine.wrapBoolean(false);
            }
            return engine.wrapBoolean(store.RemoveAsync(args[off].asString()));
        });
        table.rawset("GetKeys", args -> {
            ILuaTable keys = engine.createTable();
            List<String> stored = store.GetKeys();
            for (int i = 0; i < stored.size(); i++) {
                keys.rawset(i + 1, engine.wrapString(stored.get(i)));
            }
            return keys;
        });
        table.rawset("IncrementAsync", args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_TWO_ARGS) {
                throw new IllegalArgumentException("IncrementAsync requires (key, delta)");
            }
            return engine.wrapNumber(store.IncrementAsync(args[off].asString(), args[off + 1].asDouble()));
        });
        table.rawset("Flush", args -> {
            store.Flush();
            return engine.nilValue();
        });
        aliasDataStoreMethods(table);
        return table;
    }

    private static void aliasDataStoreMethods(ILuaTable table) {
        String[][] aliases = {
                {"GetAsync", "getAsync"},
                {"SetAsync", "setAsync"},
                {"RemoveAsync", "removeAsync"},
                {"GetKeys", "getKeys"},
                {"IncrementAsync", "incrementAsync"},
                {"Flush", "flush"}
        };
        for (String[] alias : aliases) {
            ILuaValue fn = table.rawget(alias[0]);
            if (fn != null && fn.isFunction()) {
                table.rawset(alias[1], fn);
            }
        }
    }

    private static ILuaValue wrapStoredValue(ILuaEngine engine, Object res) {
        if (res instanceof ILuaValue lv) {
            return lv;
        }
        if (res instanceof String s) {
            return engine.wrapString(s);
        }
        if (res instanceof Number n) {
            return engine.wrapNumber(n.doubleValue());
        }
        if (res instanceof Boolean b) {
            return engine.wrapBoolean(b);
        }
        if (res == null) {
            return engine.nilValue();
        }
        return engine.wrapUserdata(res);
    }

    public static void registerBindings(ILuaEngine engine, IRobloxStorageService storageService) {
        registerValueStores(engine, storageService);
        registerStorageTable(engine, storageService);
    }

    private static void registerValueStores(ILuaEngine engine, IRobloxStorageService storageService) {
        ILuaTable worldStorage = (ILuaTable) wrapDataStore(engine, storageService.GetWorldStorage());
        ILuaTable sessionStorage = (ILuaTable) wrapDataStore(engine, storageService.GetSessionStorage());

        ILuaTable playerStorageLookup = engine.createTable();
        ILuaFunction getPlayerStorage = args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_ONE_ARG) {
                return engine.nilValue();
            }
            String playerUuid = args[off].asString();
            return wrapDataStore(engine, storageService.GetPlayerStorage(playerUuid));
        };
        playerStorageLookup.rawset("GetPlayerStorage", getPlayerStorage);
        playerStorageLookup.rawset("getPlayerStorage", getPlayerStorage);

        engine.registerService("WorldStorage", worldStorage);
        engine.registerService("PlayerStorage", playerStorageLookup);
        engine.registerService("SessionStorage", sessionStorage);

        engine.registerGlobal("WorldStorage", worldStorage);
        engine.registerGlobal("PlayerStorage", playerStorageLookup);
        engine.registerGlobal("SessionStorage", sessionStorage);
    }

    private static void registerStorageTable(ILuaEngine engine, IRobloxStorageService storageService) {
        ILuaTable storageTable = engine.createTable();
        ILuaFunction getPlayerStorage = args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_ONE_ARG) {
                return engine.nilValue();
            }
            return wrapDataStore(engine, storageService.GetPlayerStorage(args[off].asString()));
        };
        storageTable.rawset("GetPlayerStorage", getPlayerStorage);
        storageTable.rawset("getPlayerStorage", getPlayerStorage);
        ILuaFunction getWorldStorage = args -> wrapDataStore(engine, storageService.GetWorldStorage());
        storageTable.rawset("GetWorldStorage", getWorldStorage);
        storageTable.rawset("getWorldStorage", getWorldStorage);
        ILuaFunction getSessionStorage = args -> wrapDataStore(engine, storageService.GetSessionStorage());
        storageTable.rawset("GetSessionStorage", getSessionStorage);
        storageTable.rawset("getSessionStorage", getSessionStorage);

        ILuaFunction getValue = args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_ONE_ARG) {
                return engine.nilValue();
            }
            String key = args[off].asString();
            ILuaValue def = (args.length - off >= 2) ? args[off + 1] : engine.nilValue();
            Object res = storageService.GetSessionStorage().GetAsync(key);
            if (res == null) {
                res = storageService.GetWorldStorage().GetAsync(key);
            }
            if (res == null) {
                return def;
            }
            return wrapStoredValue(engine, res);
        };
        ILuaFunction setValue = args -> {
            int off = LuaBinder.getOffset(args);
            if (args.length - off < MIN_TWO_ARGS) {
                return engine.nilValue();
            }
            String key = args[off].asString();
            ILuaValue val = args[off + 1];
            // The key-value shorthand documented for scripts persists across restarts;
            // use the session store explicitly when transient data is wanted.
            storageService.GetWorldStorage().SetAsync(key, val);
            return engine.nilValue();
        };
        storageTable.rawset("get", getValue);
        storageTable.rawset("Get", getValue);
        storageTable.rawset("set", setValue);
        storageTable.rawset("Set", setValue);
        ILuaFunction flush = args -> {
            storageService.Flush();
            return engine.nilValue();
        };
        storageTable.rawset("Flush", flush);
        storageTable.rawset("flush", flush);

        engine.registerService("Storage", storageTable);
        engine.registerGlobal("Storage", storageTable);
        // Legacy lowercase alias used by older content scripts; both names resolve to the
        // single storage service so there is only one persistence path.
        engine.registerGlobal("storage", storageTable);
    }
}

package com.luatweaker.core.vm;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Verifies zero-copy table adapter reuse and interned string key writes/reads. */
class LuavaTableAdapterTest {

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @Test
    void reusesSameTableAdapter() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        try {
            engine.executeString("_probe = { answer = 7 }", "table_adapter_setup");
            ILuaValue tableValue = engine.getGlobalEnvironment().rawget("_probe");
            ILuaTable table = tableValue.asTable();
            Assertions.assertAll("table adapter identity and content must stay consistent",
                    () -> Assertions.assertSame(table, table.asTable(),
                            "asTable on a table adapter must reuse the same ILuaTable instance"),
                    () -> Assertions.assertEquals(7, table.rawget("answer").asInt(),
                            "reused adapter must still read the underlying luava table"));
        } finally {
            engine.shutdown();
        }
    }

    @Test
    void internedKeyWriteIsVisibleToLua() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        try {
            ILuaTable table = engine.createTable();
            table.rawset("key", 41);
            table.rawset("key", 42.0);
            engine.getGlobalEnvironment().rawset("_written", table);
            engine.executeStringOrThrow("""
                    assert(_written.key == 42, 'runtime key write must be visible to Lua')
                    _readBack = _written.key
                    """, "table_adapter_key_test");
            Assertions.assertEquals(42, engine.getGlobalEnvironment().rawget("_readBack").asInt(),
                    "the runtime key written through the adapter must be readable back from Lua");
        } finally {
            engine.shutdown();
        }
    }
}

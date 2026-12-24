package com.luatweaker.core.bind;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;

/** Verifies the shared proxy metatable, per-userdata method cache and handle invokers. */
class DynamicJavaProxyCacheTest {

    public static class CounterProbe {
        private final int id;
        private String label;

        CounterProbe(int id) {
            this.id = id;
        }

        public int getId() {
            return id;
        }

        public boolean isReady() {
            return true;
        }

        public int add(int first, int second) {
            return id + first + second;
        }

        public String mix(String text, int count, double ratio, boolean enabled) {
            return id + ":" + text + count + ":" + ratio + ":" + enabled;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }
    }

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @Test
    void sharedProxyCachesMethodFunctionsPerUserdataAndInvokesByHandle() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        try {
            engine.getGlobalEnvironment().rawset("_a", engine.wrapDynamicJavaObject(new CounterProbe(1)));
            engine.getGlobalEnvironment().rawset("_b", engine.wrapDynamicJavaObject(new CounterProbe(2)));
            engine.executeString("""
                    assert(_a.Id == 1 and _b.Id == 2, 'property getter failed')
                    local getId = _a.getId
                    assert(_a.getId == getId, 'method function must be cached per userdata')
                    assert(_b.getId ~= getId, 'different userdata must not share bound method closure')
                    assert(_a:getId() == 1 and _b:getId() == 2, 'cached method must keep instance binding')
                    assert(_a:add(2, 3) == 6 and _b:add(2, 3) == 7, 'method handle call failed')
                    assert(_a:mix('a', 2, 3.5, true) == '1:a2:3.5:true',
                        'long-arity method handle call failed')
                    assert(_a.isReady == true and _a.Ready == true, 'boolean getter mapping failed')
                    _a.Label = 'hello'
                    assert(_a.Label == 'hello' and _b.Label == nil, 'setter/getter mapping failed')
                    assert(_a.Missing == nil, 'unknown property must stay nil')
                    local ok, err = pcall(function() _a.Bogus = 1 end)
                    assert(not ok and tostring(err):find('No Java setter') ~= nil,
                        'missing setter must fail loudly: ' .. tostring(err))
                    """, "proxy_cache_test");
            assertNull(engine.getAndClearLastExecutionError(),
                    "shared proxy cache test must run cleanly");
        } finally {
            engine.shutdown();
        }
    }

    @Test
    void sharedProxyMetatableSurvivesEngineReload() {
        ILuaEngine first = LuaEngineFactory.create(false);
        first.getGlobalEnvironment().rawset("_p", first.wrapDynamicJavaObject(new CounterProbe(7)));
        first.executeString("assert(_p.Id == 7 and _p:add(1, 1) == 9)", "proxy_first_engine");
        first.shutdown();

        ILuaEngine second = LuaEngineFactory.create(false);
        try {
            second.getGlobalEnvironment().rawset("_p", second.wrapDynamicJavaObject(new CounterProbe(8)));
            second.executeString("assert(_p.Id == 8 and _p:add(1, 1) == 10)", "proxy_second_engine");
            assertNull(second.getAndClearLastExecutionError(),
                    "shared proxy metatable must work in a fresh engine after reload");
        } finally {
            second.shutdown();
        }
    }
}

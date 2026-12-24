package com.luatweaker.core.bind;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.logger.AsyncFileLogger;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies the direct luava binding fast path keeps argument/return conversion
 * parity for containers, scalar coercion, defaults, high arity and host failures.
 */
class LuaBindingFastPathTest {

    public interface ScalarApi {
        int echoInt(int value);

        long echoLong(long value);

        double echoDouble(double value);

        float echoFloat(float value);

        double wholeDouble();

        long exactLong();

        void noop();

        String explode(String message);
    }

    public interface ComplexApi {
        String echoArray(String... parts);

        int sumListValues(List<Object> values);

        String mapValue(Map<String, Object> map, String key);

        ILuaValue echoValue(ILuaValue value);

        ILuaTable echoTable(ILuaTable table);

        String fourArgs(String first, String second, int third, long fourth);
    }

    private static final class ScalarImpl implements ScalarApi {
        @Override
        public int echoInt(int value) {
            return value;
        }

        @Override
        public long echoLong(long value) {
            return value;
        }

        @Override
        public double echoDouble(double value) {
            return value;
        }

        @Override
        public float echoFloat(float value) {
            return value;
        }

        @Override
        public double wholeDouble() {
            return 5.0;
        }

        @Override
        public long exactLong() {
            return 9_007_199_254_740_993L;
        }

        @Override
        public void noop() {
            // intentionally empty: only return-value conversion is under test
        }

        @Override
        public String explode(String message) {
            throw new IllegalStateException("boom " + message);
        }
    }

    private static final class ComplexImpl implements ComplexApi {
        @Override
        public String echoArray(String... parts) {
            return String.join(",", parts);
        }

        @Override
        public int sumListValues(List<Object> values) {
            int sum = 0;
            for (Object value : values) {
                sum += ((Number) value).intValue();
            }
            return sum;
        }

        @Override
        public String mapValue(Map<String, Object> map, String key) {
            return String.valueOf(map.get(key));
        }

        @Override
        public ILuaValue echoValue(ILuaValue value) {
            return value;
        }

        @Override
        public ILuaTable echoTable(ILuaTable table) {
            return table;
        }

        @Override
        public String fourArgs(String first, String second, int third, long fourth) {
            return first + ":" + second + ":" + third + ":" + fourth;
        }
    }

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @Test
    void fastPathPreservesScalarConversions() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        try {
            LuaBinder.bind(engine, "Scalar", new ScalarImpl(), ScalarApi.class);
            engine.executeString("""
                    assert(Scalar:echoInt('42') == 42, 'numeric string int coercion failed')
                    assert(Scalar:echoInt('nope') == 0, 'non-numeric string int must stay 0')
                    assert(Scalar:echoDouble('0x10') == 16.0, 'hex string double coercion failed')
                    assert(Scalar:echoLong('1234567890123') == 1234567890123,
                        'numeric string long coercion failed')
                    assert(Scalar:echoFloat(1.5) == 1.5, 'float conversion failed')
                    local whole = Scalar:wholeDouble()
                    assert(whole == 5 and math.type(whole) == 'integer',
                        'whole double must preserve Lua integer kind, got ' .. math.type(whole))
                    assert(Scalar:exactLong() == 9007199254740993, 'exact long return lost precision')
                    assert(Scalar:noop() == nil, 'void return must map to nil')
                    """, "fast_path_scalar_test");
            assertNull(engine.getAndClearLastExecutionError(),
                    "fast path scalar conversion test must run cleanly");
        } finally {
            engine.shutdown();
        }
    }

    @Test
    void fastPathPreservesComplexConversionsAndHighArity() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        try {
            LuaBinder.bind(engine, "Complex", new ComplexImpl(), ComplexApi.class);
            engine.executeString("""
                    assert(Complex:echoArray({ 'a', 'b' }) == 'a,b', 'array conversion failed')
                    assert(Complex:sumListValues({ 1, 2, 3 }) == 6, 'list conversion failed')
                    assert(Complex:mapValue({ answer = 42 }, 'answer') == '42', 'map conversion failed')
                    local fn = function() end
                    assert(type(Complex:echoValue(fn)) == 'function', 'ILuaValue passthrough failed')
                    assert(Complex:echoTable({ name = 'x' }).name == 'x', 'ILuaTable passthrough failed')
                    assert(Complex:fourArgs('a', 'b', 3, 4) == 'a:b:3:4', 'high-arity call failed')
                    """, "fast_path_complex_test");
            assertNull(engine.getAndClearLastExecutionError(),
                    "fast path complex conversion test must run cleanly");
        } finally {
            engine.shutdown();
        }
    }

    @Test
    void fastPathWrapsHostFailureWithMethodNameAndCause() {
        ILuaEngine engine = LuaEngineFactory.create(false);
        try {
            LuaBinder.bind(engine, "Scalar", new ScalarImpl(), ScalarApi.class);
            engine.executeString("""
                    local ok, err = pcall(function() Scalar:explode('x') end)
                    assert(not ok, 'host exception must propagate as a Lua error')
                    local text = tostring(err)
                    assert(text:find('Lua binding failed for explode') ~= nil,
                        'error must name the bound method: ' .. text)
                    assert(text:find('boom x') ~= nil,
                        'error must keep the host message: ' .. text)
                    """, "fast_path_error_test");
            assertNull(engine.getAndClearLastExecutionError(),
                    "pcall-based host failure test must run cleanly");
        } finally {
            engine.shutdown();
        }
    }
}

package com.luatweaker.client;

import com.luatweaker.api.log.ILuaTweakerLog;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.client.tween.TweenImpl;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the failure path of {@link TweenImpl}: unknown easing enums must be reported through the
 * engine log and fall back to LINEAR/OUT instead of silently doing nothing.
 */
class TweenFailureLoggingTest {

    private static final String VALUE_KEY = "Value";

    /** Test double that records WARNING entries only; all other levels are intentionally ignored. */
    private static final class CapturingLog implements ILuaTweakerLog {
        final List<String> warnings = new ArrayList<>();

        @Override
        public void info(LogStage stage, String message) {
        }

        @Override
        public void warn(LogStage stage, String message) {
            warnings.add(stage + ": " + message);
        }

        @Override
        public void error(LogStage stage, String message) {
        }

        @Override
        public void debug(LogStage stage, String message) {
        }

        @Override
        public void script(LogStage stage, String message, String file, int line) {
        }

        @Override
        public void recipe(LogStage stage, String recipeId, String outputItem, String details) {
        }

        @Override
        public void section(String title) {
        }
    }

    private ILuaTweakerLog previousLog;
    private CapturingLog capture;
    private ILuaEngine engine;
    private ILuaTable instance;

    @BeforeEach
    void installCapturingLog() {
        previousLog = LuaTweakerLog.get();
        capture = new CapturingLog();
        LuaTweakerLog.set(capture);
        engine = LuaEngineFactory.create(false);
        instance = engine.createTable();
        instance.rawset(VALUE_KEY, engine.wrapNumber(0.0));
    }

    @AfterEach
    void restoreLog() {
        engine.shutdown();
        if (previousLog != null) {
            LuaTweakerLog.set(previousLog);
        }
    }

    /** Plays one half-second tick of a 1s LINEAR tween created with invalid enum names. */
    private void runTweenWithInvalidEnums() {
        ILuaTable tweenInfo = engine.createTable();
        tweenInfo.rawset("Duration", engine.wrapNumber(1.0));
        tweenInfo.rawset("EasingStyle", engine.wrapString("NO_SUCH_STYLE"));
        tweenInfo.rawset("EasingDirection", engine.wrapString("NO_SUCH_DIRECTION"));

        ILuaTable properties = engine.createTable();
        properties.rawset(VALUE_KEY, engine.wrapNumber(10.0));

        TweenImpl tween = new TweenImpl(engine, instance, tweenInfo, properties);
        tween.play();
        tween.tick(0.5);
    }

    @Test
    void invalidEasingStyleIsLogged() {
        runTweenWithInvalidEnums();
        assertTrue(capture.warnings.stream().anyMatch(warning -> warning.contains("EasingStyle")
                        && warning.contains("NO_SUCH_STYLE")),
                "an invalid EasingStyle must be logged with the offending value: " + capture.warnings);
    }

    @Test
    void invalidEasingDirectionIsLogged() {
        runTweenWithInvalidEnums();
        assertTrue(capture.warnings.stream().anyMatch(warning -> warning.contains("EasingDirection")
                        && warning.contains("NO_SUCH_DIRECTION")),
                "an invalid EasingDirection must be logged with the offending value: "
                        + capture.warnings);
    }

    @Test
    void invalidEnumsFallBackToLinearOut() {
        runTweenWithInvalidEnums();
        assertEquals(5.0, instance.rawget(VALUE_KEY).asDouble(), 1e-9,
                "invalid enums must fall back to LINEAR/OUT interpolation (halfway after 0.5s)");
    }

    @Test
    void nanDeltaTimeDoesNotPoisonTheTargetValue() {
        ILuaTable tweenInfo = engine.createTable();
        tweenInfo.rawset("Duration", engine.wrapNumber(1.0));
        ILuaTable properties = engine.createTable();
        properties.rawset(VALUE_KEY, engine.wrapNumber(10.0));
        TweenImpl tween = new TweenImpl(engine, instance, tweenInfo, properties);

        tween.play();
        tween.tick(Double.NaN);

        assertEquals(0.0, instance.rawget(VALUE_KEY).asDouble(), 1e-9,
                "a NaN frame delta must not write NaN into the target table");
    }
}

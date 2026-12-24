package com.luatweaker.interaction;

import com.luatweaker.api.interaction.IInteractableEntity;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Pins the documented {@code Entities.SpawnMob} primitive: Vector3/table and numeric positions,
 * the optional setup callback, camelCase/PascalCase aliases, loud argument validation and the
 * nil result when the platform refuses the spawn.
 */
class EntitySpawnBindingTest {

    private ILuaEngine engine;
    private RecordingEntityPlatform platform;

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        InteractionLuaBinding.registerBindings(engine);
        platform = new RecordingEntityPlatform();
        Platform.setEntity(platform.proxy());
        Platform.setInteraction(new MockPlatformInteraction() {
            @Nullable
            @Override
            public IInteractableEntity getInteractableEntity(Object rawEntity) {
                return rawEntity instanceof IInteractableEntity entity ? entity : null;
            }
        });
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
        Platform.setInteraction(null);
        Platform.setEntity(null);
    }

    @Test
    void spawnMobAcceptsTablePositionAndCallsSetupCallback() {
        engine.executeStringOrThrow("""
                _spawned = Entities.SpawnMob('minecraft:wisp', { X = 10.5, Y = 64, Z = -3 }, function(mob)
                    _callbackType = mob:GetType()
                    _callbackX = mob:GetX()
                end)
                _spawnedType = _spawned:GetType()
                """, "spawn_mob_table");

        Assertions.assertAll("SpawnMob must parse a Vector3 table and run its setup callback",
                () -> Assertions.assertEquals("spawnEntity minecraft:wisp 10.5,64.0,-3.0",
                        platform.spawnCalls.get(0), "the platform must receive the parsed coordinates"),
                () -> Assertions.assertEquals("minecraft:wisp",
                        engine.getGlobalEnvironment().rawget("_callbackType").asString(),
                        "the setup callback must receive the wrapped entity"),
                () -> Assertions.assertEquals(10.5,
                        engine.getGlobalEnvironment().rawget("_callbackX").asDouble(), 1e-9,
                        "the callback entity must expose its live coordinates"),
                () -> Assertions.assertEquals("minecraft:wisp",
                        engine.getGlobalEnvironment().rawget("_spawnedType").asString(),
                        "SpawnMob must return the wrapped spawned entity"));
    }

    @Test
    void spawnMobAcceptsNumericCoordinatesAndColonCall() {
        engine.executeStringOrThrow("""
                _numericSpawn = Entities:SpawnMob('minecraft:zombie', 1, 2, 3)
                _numericType = _numericSpawn:GetType()
                """, "spawn_mob_numeric");

        Assertions.assertAll("SpawnMob must accept numeric coordinates through a colon call",
                () -> Assertions.assertEquals("spawnEntity minecraft:zombie 1.0,2.0,3.0",
                        platform.spawnCalls.get(0), "the numeric coordinates must reach the platform"),
                () -> Assertions.assertEquals("minecraft:zombie",
                        engine.getGlobalEnvironment().rawget("_numericType").asString(),
                        "the spawned entity must be a usable Lua entity table"));
    }

    @Test
    void spawnAliasesExistAndSpawnEntityAcceptsPascalCase() {
        engine.executeStringOrThrow("""
                assert(type(Entities.SpawnMob) == 'function' and type(Entities.spawnMob) == 'function',
                    'SpawnMob aliases must both be functions')
                assert(type(Entities.SpawnEntity) == 'function',
                    'SpawnEntity alias must be registered')
                _aliasSpawn = Entities.SpawnEntity('minecraft:pig', 4, 5, 6)
                _aliasType = _aliasSpawn:GetType()
                """, "spawn_alias");

        Assertions.assertAll("spawn aliases must be registered and usable",
                () -> Assertions.assertEquals("spawnEntity minecraft:pig 4.0,5.0,6.0",
                        platform.spawnCalls.get(0), "SpawnEntity must forward to spawnEntity"),
                () -> Assertions.assertEquals("minecraft:pig",
                        engine.getGlobalEnvironment().rawget("_aliasType").asString(),
                        "SpawnEntity must return the spawned entity"));
    }

    @Test
    void spawnMobRejectsMalformedArgumentsLoudly() {
        engine.executeStringOrThrow("""
                local missingId = pcall(function() Entities.SpawnMob() end)
                local blankId = pcall(function() Entities.SpawnMob('', { X = 1, Y = 2, Z = 3 }) end)
                local badPosition = pcall(function() Entities.SpawnMob('minecraft:zombie', { X = 1, Y = 2 }) end)
                local badCallback = pcall(function()
                    Entities.SpawnMob('minecraft:zombie', { X = 1, Y = 2, Z = 3 }, 'not-a-function')
                end)
                _allRejected = (not missingId) and (not blankId) and (not badPosition) and (not badCallback)
                """, "spawn_mob_validation");

        Assertions.assertAll("malformed SpawnMob arguments must fail loudly without spawning",
                () -> Assertions.assertTrue(
                        engine.getGlobalEnvironment().rawget("_allRejected").asBoolean(),
                        "missing, blank, malformed or callback-typed arguments must raise Lua errors"),
                () -> Assertions.assertTrue(platform.spawnCalls.isEmpty(),
                        "no invalid call may reach the platform spawner"));
    }

    @Test
    void spawnMobReturnsNilWhenPlatformRefuses() {
        platform.spawnSucceeds = false;
        engine.executeStringOrThrow("""
                _refusedIsNil = Entities.SpawnMob('minecraft:zombie', { X = 1, Y = 2, Z = 3 }) == nil
                """, "spawn_mob_refused");

        Assertions.assertTrue(engine.getGlobalEnvironment().rawget("_refusedIsNil").asBoolean(),
                "a refused spawn must return nil so scripts can branch on failure");
    }

    @Test
    void setupCallbackFailureIsReported() {
        engine.executeString("""
                _entityAfterCallbackError = Entities.SpawnMob('minecraft:zombie',
                    { X = 1, Y = 2, Z = 3 }, function()
                        error('setup boom')
                    end)
                """, "spawn_mob_callback_error");
        String error = engine.getAndClearLastExecutionError();

        Assertions.assertAll("a failing setup callback must be reported through the engine log",
                () -> Assertions.assertTrue(error != null && error.contains("setup boom"),
                        "the callback error message must be recorded on the engine"),
                () -> Assertions.assertNotNull(
                        engine.getGlobalEnvironment().rawget("_entityAfterCallbackError"),
                        "the spawn result must still be returned after a callback failure"));
    }
}

package com.luatweaker.interaction;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaFunction;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;
import org.jetbrains.annotations.Nullable;

/** Registers the EntityService table (spawn, spawn-from-NBT, shared GetEntity lookup). */
final class EntityServiceBinding {

    private static final String SPAWN_FROM_NBT = "SpawnFromNbt";
    private static final String SPAWN_ENTITY = "spawnEntity";
    private static final String SPAWN_MOB = "SpawnMob";
    private static final int POSITION_COMPONENTS = 3;
    private static final int NUMBER_POSITION_ARGS = POSITION_COMPONENTS + 1;
    private static final String POSITION_ERROR =
            "Entities.SpawnMob requires a position table {X, Y, Z} or (x, y, z) numbers";

    private record SpawnMobRequest(String entityId, double x, double y, double z,
                                   @Nullable ILuaValue onSpawn) {
    }

    private record SpawnPosition(double x, double y, double z, int nextIndex) {
    }

    private EntityServiceBinding() {
    }

    static ILuaTable bindEntityService(ILuaEngine engine, ILuaTable workspaceTable) {
        ILuaTable entityServiceTable = engine.createTable();
        ILuaValue sigClass = engine.getGlobalEnvironment().rawget("Signal");
        ILuaValue entitySpawnedSignal = engine.nilValue();
        if (sigClass != null && !sigClass.isNil()) {
            ILuaValue sigNew = sigClass.asTable().rawget(InteractionBindingSupport.NEW_METHOD);
            entitySpawnedSignal = engine.callFunction(sigNew, sigClass);
            entityServiceTable.rawset("EntitySpawned", entitySpawnedSignal);
        }
        final ILuaValue spawnedSignal = entitySpawnedSignal;
        ILuaFunction spawnEntityFn = args -> {
            int off = LuaBinder.getOffset(args);
            if (!InteractionBindingSupport.hasMinArgs(args, off, 4)) {
                return engine.nilValue();
            }
            String type = args[off].asString();
            double x = args[off + 1].asDouble();
            double y = args[off + 2].asDouble();
            double z = args[off + 3].asDouble();
            Object spawned = com.luatweaker.api.pal.Platform.getEntity().spawnEntity(type, x, y, z);
            return wrapAndFire(engine, spawned, spawnedSignal);
        };
        entityServiceTable.rawset(SPAWN_ENTITY, spawnEntityFn);
        entityServiceTable.rawset("SpawnEntity", spawnEntityFn);
        ILuaFunction spawnMobFn = args -> spawnMob(engine, args, spawnedSignal);
        entityServiceTable.rawset(SPAWN_MOB, spawnMobFn);
        entityServiceTable.rawset("spawnMob", spawnMobFn);
        entityServiceTable.rawset(SPAWN_FROM_NBT, args -> {
            int off = LuaBinder.getOffset(args);
            if (!InteractionBindingSupport.hasMinArgs(args, off, 5)) {
                return engine.nilValue();
            }
            String dimension = args[off].asString();
            double x = args[off + 1].asDouble();
            double y = args[off + 2].asDouble();
            double z = args[off + 3].asDouble();
            String nbtJson = args[off + 4].asString();
            Object spawned = com.luatweaker.api.pal.Platform.getEntity()
                    .spawnEntityFromNbt(dimension, x, y, z, nbtJson);
            return wrapAndFire(engine, spawned, spawnedSignal);
        });
        entityServiceTable.rawset("spawnFromNbt", entityServiceTable.rawget(SPAWN_FROM_NBT));
        entityServiceTable.rawset("GetEntity", workspaceTable.rawget(InteractionBindingSupport.METHOD_GET_ENTITY));
        entityServiceTable.rawset("getEntity", workspaceTable.rawget(InteractionBindingSupport.METHOD_GET_ENTITY));
        return entityServiceTable;
    }

    private static ILuaValue spawnMob(ILuaEngine engine, ILuaValue[] args,
                                      @Nullable ILuaValue signal) {
        SpawnMobRequest request = readSpawnMobRequest(args);
        Object spawned = com.luatweaker.api.pal.Platform.getEntity().spawnEntity(
                request.entityId(), request.x(), request.y(), request.z());
        if (spawned == null) {
            return engine.nilValue();
        }
        ILuaValue wrapped = wrapEntity(engine, spawned);
        if (request.onSpawn() != null && !wrapped.isNil()) {
            engine.callFunction(request.onSpawn(), wrapped);
        }
        fireSpawned(engine, wrapped, signal);
        return wrapped;
    }

    private static SpawnMobRequest readSpawnMobRequest(ILuaValue... args) {
        int off = LuaBinder.getOffset(args);
        String entityId = requireEntityId(args, off);
        SpawnPosition position = parseSpawnPosition(args, off);
        ILuaValue onSpawn = readOnSpawn(args, position.nextIndex());
        return new SpawnMobRequest(entityId, position.x(), position.y(), position.z(), onSpawn);
    }

    private static String requireEntityId(ILuaValue[] args, int off) {
        if (args.length <= off || args[off] == null || !args[off].isString()) {
            throw new IllegalArgumentException(
                    "Entities.SpawnMob(entityId, pos[, onSpawn]) requires an entity id string");
        }
        String entityId = args[off].asString();
        if (entityId.isBlank()) {
            throw new IllegalArgumentException("Entities.SpawnMob entityId must not be blank");
        }
        return entityId;
    }

    private static SpawnPosition parseSpawnPosition(ILuaValue[] args, int off) {
        int positionIndex = off + 1;
        if (args.length <= positionIndex) {
            throw new IllegalArgumentException(POSITION_ERROR);
        }
        if (args[positionIndex] != null && args[positionIndex].isTable()) {
            double[] position = InteractionVectors.readVector(args[positionIndex]);
            requirePositionComponents(position);
            return new SpawnPosition(position[0], position[1], position[2], positionIndex + 1);
        }
        if (!InteractionBindingSupport.hasMinArgs(args, off, NUMBER_POSITION_ARGS)) {
            throw new IllegalArgumentException(POSITION_ERROR);
        }
        double[] position = InteractionVectors.readNumbers(args, positionIndex, POSITION_COMPONENTS);
        requirePositionComponents(position);
        return new SpawnPosition(position[0], position[1], position[2],
                positionIndex + POSITION_COMPONENTS);
    }

    private static void requirePositionComponents(double... position) {
        if (position.length != POSITION_COMPONENTS) {
            throw new IllegalArgumentException(
                    "Entities.SpawnMob position must contain numeric X, Y and Z values");
        }
    }

    private static ILuaValue readOnSpawn(ILuaValue[] args, int index) {
        if (args.length <= index || args[index] == null || args[index].isNil()) {
            return null;
        }
        if (!args[index].isFunction()) {
            throw new IllegalArgumentException(
                    "Entities.SpawnMob optional onSpawn argument must be a function");
        }
        return args[index];
    }

    private static ILuaValue wrapAndFire(ILuaEngine engine, @Nullable Object spawned,
                                         @Nullable ILuaValue signal) {
        if (spawned == null) {
            return engine.nilValue();
        }
        ILuaValue wrapped = wrapEntity(engine, spawned);
        fireSpawned(engine, wrapped, signal);
        return wrapped;
    }

    private static ILuaValue wrapEntity(ILuaEngine engine, @Nullable Object spawned) {
        if (spawned == null) {
            return engine.nilValue();
        }
        return InteractionLuaBinding.getWrappedEntity(engine, spawned);
    }

    private static void fireSpawned(ILuaEngine engine, ILuaValue wrapped, @Nullable ILuaValue signal) {
        if (signal != null && !signal.isNil()) {
            ILuaValue fireFn = signal.asTable().rawget("Fire");
            if (fireFn != null && !fireFn.isNil()) {
                engine.callFunction(fireFn, signal, wrapped);
            }
        }
    }
}

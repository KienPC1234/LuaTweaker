package com.luatweaker.common.dimension;

import com.luatweaker.api.event.IEventService;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.common.entity.MinecraftPlayerWrapper;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.entities.EntitiesLuaBinding;
import com.luatweaker.spawn.SpawnRuleServiceImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Fires Lua spawn events and wraps players for {@link DimensionMobSpawner}.
 */
final class DimensionSpawnEvents {

    private DimensionSpawnEvents() {
    }

    static ILuaTable playerLuaTable(SpawnRuleServiceImpl spawnRules, ServerPlayer player) {
        MinecraftPlayerWrapper wrapper = new MinecraftPlayerWrapper(player);
        return EntitiesLuaBinding.createPlayerLuaTable(spawnRules.getEngine(), wrapper);
    }

    static boolean fireSpawnAttempt(String dimensionId, String entityId, BlockPos pos, String reason) {
        Object events = LuaServiceRegistry.get("Events");
        if (!(events instanceof IEventService eventService)) {
            return true;
        }
        ILuaTable payload = buildPayload(eventService, dimensionId, entityId, pos);
        payload.rawset("reason", reason);
        return eventService.fireCancellable("MobSpawnAttempt", payload);
    }

    static void fireSpawned(String dimensionId, String entityId, BlockPos pos) {
        Object events = LuaServiceRegistry.get("Events");
        if (!(events instanceof IEventService eventService)) {
            return;
        }
        eventService.fireEvent("MobSpawned", buildPayload(eventService, dimensionId, entityId, pos));
    }

    private static ILuaTable buildPayload(IEventService eventService, String dimensionId,
                                          String entityId, BlockPos pos) {
        ILuaTable payload = eventService.getEngine().createTable();
        payload.rawset("dimensionId", dimensionId);
        payload.rawset("entityId", entityId);
        payload.rawset("x", pos.getX());
        payload.rawset("y", pos.getY());
        payload.rawset("z", pos.getZ());
        return payload;
    }
}

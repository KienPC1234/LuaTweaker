package com.luatweaker.common.entity;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.entity.IPlayer;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.IPlatformEntity;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.common.CommonServerHolder;
import com.luatweaker.common.entity.ai.MobGoalHelper;
import com.luatweaker.common.interaction.EntitySpawner;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MinecraftEntityPlatform implements IPlatformEntity {
    @Override
    public void addCustomGoal(@NotNull IEntity entity, int priority, @NotNull ILuaTable goalTable, @NotNull ILuaEngine engine, boolean isTargetSelector) {
        MobGoalHelper.addCustomGoal(entity, priority, goalTable, engine, isTargetSelector);
    }

    @Override
    public void removeCustomGoal(@NotNull IEntity entity, @NotNull ILuaTable goalTable) {
        MobGoalHelper.removeCustomGoal(entity, goalTable);
    }

    @Override
    public void clearCustomGoals(@NotNull IEntity entity) {
        MobGoalHelper.clearCustomGoals(entity);
    }

    @Override
    public void addMeleeAttackGoal(@NotNull IEntity entity, int priority, double speed, boolean pauseWhenMobIdle) {
        MobGoalHelper.addMeleeAttackGoal(entity, priority, speed, pauseWhenMobIdle);
    }

    @Override
    public void addHurtByTargetGoal(@NotNull IEntity entity, int priority) {
        MobGoalHelper.addHurtByTargetGoal(entity, priority);
    }

    @Override
    public void addNearestAttackableTargetGoal(@NotNull IEntity entity, int priority, @NotNull String targetType) {
        MobGoalHelper.addNearestAttackableTargetGoal(entity, priority, targetType);
    }

    @Override
    public void addFloatGoal(@NotNull IEntity entity, int priority) {
        MobGoalHelper.addFloatGoal(entity, priority);
    }

    @Override
    public void addWanderGoal(@NotNull IEntity entity, int priority, double speed) {
        MobGoalHelper.addWanderGoal(entity, priority, speed);
    }

    @Override
    public void addLookAtGoal(@NotNull IEntity entity, int priority, double distance, @NotNull String targetType) {
        MobGoalHelper.addLookAtGoal(entity, priority, distance, targetType);
    }

    @Override
    public void addLookAroundGoal(@NotNull IEntity entity, int priority) {
        MobGoalHelper.addLookAroundGoal(entity, priority);
    }

    @Override
    public void addPanicGoal(@NotNull IEntity entity, int priority, double speed) {
        MobGoalHelper.addPanicGoal(entity, priority, speed);
    }

    @Override
    public void addAvoidGoal(@NotNull IEntity entity, int priority, @NotNull String targetType,
                             double distance, double walkSpeed, double sprintSpeed) {
        MobGoalHelper.addAvoidGoal(entity, priority, targetType,
                distance, walkSpeed, sprintSpeed);
    }

    @Override
    public void addLeapGoal(@NotNull IEntity entity, int priority, double strength) {
        MobGoalHelper.addLeapGoal(entity, priority, strength);
    }

    @Override
    public void addBreakDoorGoal(@NotNull IEntity entity, int priority, boolean hardOnly) {
        MobGoalHelper.addBreakDoorGoal(entity, priority, hardOnly);
    }

    @Override
    public void addTemptGoal(@NotNull IEntity entity, int priority, double speed, @NotNull String itemId) {
        MobGoalHelper.addTemptGoal(entity, priority, speed, itemId);
    }

    @Override
    public void addMoveToTargetGoal(@NotNull IEntity entity, int priority, double speed, double maxDistance) {
        MobGoalHelper.addMoveToTargetGoal(entity, priority, speed, maxDistance);
    }

    @Override
    public @NotNull List<Map<String, Object>> listGoals(@NotNull IEntity entity) {
        return MobGoalHelper.listGoals(entity);
    }

    @Override
    @Nullable
    public IPlayer getPlayer(@NotNull String uuid) {
        MinecraftServer server = CommonServerHolder.get();
        if (server != null) {
            try {
                UUID id = UUID.fromString(uuid);
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    return new MinecraftPlayerWrapper(player);
                }
            } catch (IllegalArgumentException e) {
                LuaTweakerLog.get().warn(
                        LogStage.SYSTEM,
                        "Ignoring malformed player uuid '" + uuid + "': " + e.getMessage());
            }
        }
        return null;
    }

    @Override
    public List<IPlayer> getAllPlayers() {
        MinecraftServer server = CommonServerHolder.get();
        if (server != null) {
            List<IPlayer> list = new ArrayList<>();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                list.add(new MinecraftPlayerWrapper(player));
            }
            return list;
        }
        return List.of();
    }

    @Override
    @Nullable
    public IPlayer getLocalPlayer() {
        return Platform.getClient().getLocalPlayer();
    }

    @Override
    @Nullable
    public Object spawnEntity(@NotNull String entityId, double x, double y, double z) {
        return EntitySpawner.spawnEntity(entityId, x, y, z);
    }

    @Override
    @Nullable
    public Object spawnEntityFromNbt(@NotNull String dimension, double x, double y, double z,
                                     @NotNull String nbtJson) {
        return EntitySpawner.spawnFromNbt(
                dimension, x, y, z, nbtJson);
    }
}

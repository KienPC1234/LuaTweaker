package com.luatweaker.common.interaction;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.interaction.IInteractableEntity;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.CommonServerHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public final class EntityInteractionHelper {
    private static final String PROJECTILE_FIRE_ERROR_PREFIX = "[Projectile] Cannot fire '";

    private EntityInteractionHelper() {}

    public static void lookAt(@NotNull IEntity actor, double x, double y, double z) {
        if (actor.getRawEntity() instanceof Entity entity) {
            EntityLookControl.lookAt(entity, x, y, z);
        }
    }

    public static void lookAt(@NotNull IEntity actor, @NotNull IEntity target) {
        if (actor.getRawEntity() instanceof Entity entity && target.getRawEntity() instanceof Entity targetEntity) {
            EntityLookControl.lookAt(entity, targetEntity);
        }
    }

    @Nullable
    public static IInteractableEntity getInteractableEntity(@NotNull String uuid) {
        return EntitySpawner.findInteractable(CommonServerHolder.get(), UUID.fromString(uuid));
    }

    public static void shootProjectile(@NotNull IEntity shooter, @NotNull String projectileType, double speed,
                                       double inaccuracy) {
        if (!(shooter.getRawEntity() instanceof LivingEntity living)) {
            warn(PROJECTILE_FIRE_ERROR_PREFIX + projectileType + "': shooter raw entity is not a LivingEntity");
            return;
        }
        living.swing(InteractionHand.MAIN_HAND, true);
        boolean serverSide = ServerLevels.onServer(living.level(),
                level -> fireFromRotation(level, living, projectileType, speed, inaccuracy));
        if (!serverSide) {
            warn(PROJECTILE_FIRE_ERROR_PREFIX + projectileType + "': shooter's level is not a ServerLevel");
        }
    }

    private static void fireFromRotation(ServerLevel level, LivingEntity living, String projectileType,
                                         double speed, double inaccuracy) {
        Vec3 spawnPos = living.getEyePosition().add(living.getLookAngle().scale(1.2));
        Projectile projectile =
                ProjectileFactory.create(level, living, projectileType);
        projectile.setOwner(living);
        projectile.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        projectile.shootFromRotation(living, living.getXRot(), living.getYRot(), 0.0F,
                (float) speed, (float) inaccuracy);
        level.addFreshEntity(projectile);
        LuaTweakerLog.get().info(
                LogStage.SYSTEM,
                "[Projectile] Fired projectile '" + projectileType + "' at pos ("
                        + String.format("%.2f, %.2f, %.2f", spawnPos.x, spawnPos.y, spawnPos.z)
                        + ") with speed " + speed);
    }

    @Nullable
    public static IEntity shootProjectileAt(@NotNull IEntity shooter, @NotNull String projectileType,
                                            @NotNull IEntity target, double speed) {
        if (!(shooter.getRawEntity() instanceof LivingEntity living)
                || !(target.getRawEntity() instanceof LivingEntity targetLiving)) {
            warn(PROJECTILE_FIRE_ERROR_PREFIX + projectileType + "': shooter or target is not a LivingEntity");
            return null;
        }
        living.swing(InteractionHand.MAIN_HAND, true);
        if (!(living.level() instanceof ServerLevel)) {
            warn(PROJECTILE_FIRE_ERROR_PREFIX + projectileType + "': shooter's level is not a ServerLevel");
            return null;
        }
        return ServerLevels.map(ServerLevels.asServer(living.level()), null,
                level -> fireAtTarget(level, living, projectileType, targetLiving, speed));
    }

    @NotNull
    private static IEntity fireAtTarget(ServerLevel level, LivingEntity living, String projectileType,
                                        LivingEntity targetLiving, double speed) {
        Vec3 spawnPos = living.getEyePosition().add(living.getLookAngle().scale(1.2));
        Projectile projectile =
                ProjectileFactory.create(level, living, projectileType);
        projectile.setOwner(living);
        projectile.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        // Aim at the target's body center, not the partial-tick interpolated feet position.
        double targetY = targetLiving.getY() + targetLiving.getBbHeight() * 0.5;
        projectile.shoot(targetLiving.getX() - spawnPos.x,
                targetY - spawnPos.y,
                targetLiving.getZ() - spawnPos.z, (float) speed, 1.0F);
        level.addFreshEntity(projectile);
        LuaTweakerLog.get().info(
                LogStage.SYSTEM,
                "[Projectile] Fired projectile '" + projectileType + "' at target '"
                        + targetLiving.getDisplayName().getString() + "' with speed " + speed);
        return new MinecraftInteractableEntity(projectile);
    }

    public static Optional<EntityType<?>> resolveEntityType(String entityId) {
        return EntitySpawner.resolveEntityType(entityId);
    }

    public static Object spawnEntity(@NotNull String entityId, double x, double y, double z) {
        return EntitySpawner.spawnEntity(entityId, x, y, z);
    }

    private static void warn(@NotNull String message) {
        LuaTweakerLog.get().warn(LogStage.SYSTEM, message);
    }
}



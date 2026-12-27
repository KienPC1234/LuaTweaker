package com.luatweaker.common.interaction;

import com.luatweaker.api.content.ProjectileDefinition;
import com.luatweaker.content.ProjectileRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

/** Builds the projectile entity for {@code Entity:ShootProjectile}. */
final class ProjectileFactory {

    private static final double EXPLOSIVE_POWER_THRESHOLD = 1.0;

    private ProjectileFactory() {
    }

    @NotNull
    static Projectile create(@NotNull ServerLevel level, @NotNull LivingEntity shooter, @NotNull String type) {
        Vec3 look = shooter.getLookAngle().scale(0.5);
        // Custom projectile definitions registered via Content.registerProjectile
        // take priority: explosionPower > 1 becomes a LargeFireball, otherwise a
        // SmallFireball; damage/trailParticle are recorded for the definition.
        ProjectileDefinition definition = ProjectileRegistry.get(type);
        if (definition != null) {
            if (definition.explosionPower() > EXPLOSIVE_POWER_THRESHOLD) {
                return new LargeFireball(level, shooter, look,
                        (int) Math.round(definition.explosionPower()));
            }
            return new SmallFireball(level, shooter, look);
        }
        if (type.contains("dragon_fireball")) {
            return new DragonFireball(level, shooter, look);
        }
        if (type.contains("wither_skull")) {
            return new WitherSkull(level, shooter, look);
        }
        if (type.contains("small_fireball") || type.contains("ruby_orb")) {
            return new SmallFireball(level, shooter, look);
        }
        if (type.contains("snowball")) {
            return new Snowball(level, shooter);
        }
        return new LargeFireball(level, shooter, look, 2);
    }
}

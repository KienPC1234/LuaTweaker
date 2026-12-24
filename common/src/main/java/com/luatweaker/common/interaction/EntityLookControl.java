package com.luatweaker.common.interaction;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.NotNull;

/** Shared look-at math for entity and player wrappers. */
final class EntityLookControl {

    private EntityLookControl() {
    }

    static void lookAt(@NotNull Entity entity, double x, double y, double z) {
        if (entity instanceof Mob mob) {
            mob.getLookControl().setLookAt(x, y, z);
            return;
        }
        double dx = x - entity.getX();
        double dy = y - (entity.getY() + entity.getEyeHeight());
        double dz = z - entity.getZ();
        double dh = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dh));
        entity.setYRot(yaw);
        entity.setXRot(pitch);
        entity.setYHeadRot(yaw);
    }

    static void lookAt(@NotNull Entity entity, @NotNull Entity target) {
        if (entity instanceof Mob mob) {
            mob.getLookControl().setLookAt(target, 10.0f, (float) mob.getMaxHeadXRot());
        } else {
            lookAt(entity, target.getX(), target.getY() + target.getEyeHeight(), target.getZ());
        }
    }
}

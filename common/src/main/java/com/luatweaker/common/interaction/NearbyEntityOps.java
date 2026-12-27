package com.luatweaker.common.interaction;

import com.luatweaker.api.entity.IEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Collects Lua entity wrappers for living entities near a center entity.
 */
final class NearbyEntityOps {

    private NearbyEntityOps() {
    }

    @NotNull
    static List<IEntity> nearbyEntities(@NotNull IEntity center, double radius) {
        List<IEntity> result = new ArrayList<>();
        if (center.getRawEntity() instanceof Entity mcEntity) {
            collectNearbyEntities(mcEntity, radius, result);
        }
        return result;
    }

    private static void collectNearbyEntities(Entity mcEntity, double radius, List<IEntity> result) {
        if (!(mcEntity.level() instanceof ServerLevel)) {
            return;
        }
        var area = mcEntity.getBoundingBox().inflate(radius);
        ServerLevels.run(ServerLevels.asServer(mcEntity.level()), level -> {
            for (LivingEntity living : level.getEntitiesOfClass(
                    LivingEntity.class, area, candidate -> !Objects.equals(candidate, mcEntity))) {
                result.add(new MinecraftInteractableEntity(living));
            }
        });
    }
}

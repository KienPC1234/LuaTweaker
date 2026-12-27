package com.luatweaker.common.interaction;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.common.integration.geckolib.GeoControllerSupport;
import com.luatweaker.common.network.ItemAnimationPayload;
import dev.architectury.networking.NetworkManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

/** Geo/vanilla animation dispatch for {@code Entity:PlayAnimation}. */
public final class EntityAnimationHelper {

    private static final String ANIMATION_SWING = "swing";
    private static final String ANIMATION_OFFHAND_SWING = "offhand_swing";
    private static final double DEFAULT_ANIMATION_TRANSITION = 20.0;
    private static final double DEFAULT_ANIMATION_SPEED = 1.0;

    private EntityAnimationHelper() {
    }

    public static void stopAnimation(@NotNull IEntity entity, @NotNull String animName) {
        Platform.getInteraction().stopGeoAnimation(
                entity, GeoControllerSupport.DEFAULT_CONTROLLER, animName);
    }

    public static void playAnimation(@NotNull IEntity entity, @NotNull String animName, double speed, double transition) {
        Platform.getInteraction()
                .triggerGeoAnimation(entity, null, animName, speed, false, transition);
        if (!(entity.getRawEntity() instanceof LivingEntity living)) {
            return;
        }
        if (ANIMATION_SWING.equalsIgnoreCase(animName)) {
            living.swing(InteractionHand.MAIN_HAND, true);
            return;
        }
        if (ANIMATION_OFFHAND_SWING.equalsIgnoreCase(animName)) {
            living.swing(InteractionHand.OFF_HAND, true);
            return;
        }
        sendCustomAnimation(living, animName, speed, transition);
    }

    private static void sendCustomAnimation(LivingEntity living, String animName, double speed, double transition) {
        int duration = (int) Math.round(transition > 1.0 ? transition : DEFAULT_ANIMATION_TRANSITION);
        if (!(living.level() instanceof ServerLevel)) {
            return;
        }
        var payload = new ItemAnimationPayload(
                living.getId(), animName, duration, (float) (speed > 0 ? speed : DEFAULT_ANIMATION_SPEED));
        ((ServerLevel) living.level()).getChunkSource().broadcast(living, NetworkManager.toPacket(NetworkManager.Side.S2C, payload, living.level().registryAccess()));
        if (living instanceof ServerPlayer player) {
            NetworkManager.sendToPlayer(player, payload);
        }
    }
}

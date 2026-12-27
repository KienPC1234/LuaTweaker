package com.luatweaker.common.interaction;

import com.luatweaker.api.interaction.IInteractableEntity;
import com.luatweaker.common.entity.MinecraftEntityWrapper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Single entity wrapper (AGENTS.md 5.2): extends {@link MinecraftEntityWrapper}
 * so the full {@link com.luatweaker.api.entity.IEntity} surface is inherited,
 * and adds only the {@link IInteractableEntity}-specific operations (player
 * messaging, titles, item giving, NBT, fire state, lookAt).
 */
public class MinecraftInteractableEntity extends MinecraftEntityWrapper implements IInteractableEntity {

    public MinecraftInteractableEntity(@NotNull Entity entity) {
        super(entity);
    }

    @Override
    @NotNull
    public String getId() {
        return entity.getUUID().toString();
    }

    @Override
    public void setPosition(double x, double y, double z) {
        entity.teleportTo(x, y, z);
    }

    @Override
    public void lookAt(double x, double y, double z) {
        EntityLookControl.lookAt(entity, x, y, z);
    }

    @Override
    public void lookAt(@NotNull Object targetEntity) {
        if (targetEntity instanceof Entity mcTarget) {
            EntityLookControl.lookAt(entity, mcTarget);
        }
    }

    @Override
    public void SendMessage(@NotNull String message) {
        if (entity instanceof ServerPlayer player) {
            player.sendSystemMessage(Component.literal(message));
        }
    }

    @Override
    public void SendTitle(@NotNull String title, @NotNull String subtitle) {
        if (entity instanceof ServerPlayer player) {
            player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
        }
    }

    @Override
    public void SendOverlayMessage(@NotNull String message) {
        if (entity instanceof ServerPlayer player) {
            player.displayClientMessage(Component.literal(message), true);
        }
    }

    @Override
    public boolean GiveItem(@NotNull String itemId, int count) {
        if (entity instanceof ServerPlayer player) {
            ResourceLocation rl = ResourceLocation.tryParse(itemId);
            if (rl == null) {
                return false;
            }
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != null) {
                return player.getInventory().add(new ItemStack(item, count));
            }
        }
        return false;
    }

    @Override
    public boolean isOnFire() {
        return entity.isOnFire();
    }

    @Override
    public void setOnFire(boolean onFire) {
        if (onFire) {
            entity.setRemainingFireTicks(100);
        } else {
            entity.clearFire();
        }
    }

    @Override
    public void PlayAnimation(@NotNull String animationName, double speed, double transitionLength) {
        EntityAnimationHelper.playAnimation(this, animationName, speed, transitionLength);
    }

    @Override
    public void StopAnimation(@NotNull String animationName) {
        EntityAnimationHelper.stopAnimation(this, animationName);
        getPersistentData().remove("CurrentAnimation");
    }

    @Override
    public void Destroy() {
        entity.discard();
    }
}

package com.luatweaker.common.network;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.container.CustomContainerRegistry;
import dev.architectury.networking.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/**
 * Handles serverbound container button click packets and dispatches them to
 * Lua button handlers registered on the target block.
 */
final class ContainerButtonReceiver {

    private ContainerButtonReceiver() {
    }

    static void handle(ContainerButtonPayload payload, NetworkManager.PacketContext context) {
        context.queue(() -> {
            Player player = context.getPlayer();
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return;
            }
            Level level = serverPlayer.level();
            BlockPos pos = payload.pos();
            if (!level.hasChunkAt(pos)) {
                return;
            }
            BlockState state = level.getBlockState(pos);
            var handler = CustomContainerRegistry.BUTTON_HANDLERS.get(state.getBlock());
            if (handler == null) {
                return;
            }
            try {
                Map<String, Object> posMap = Map.of("X", pos.getX(), "Y", pos.getY(), "Z", pos.getZ());
                handler.accept(posMap, payload.buttonId());
            } catch (IllegalArgumentException | IllegalStateException e) {
                LuaTweakerLog.get().error(LogStage.SYSTEM,
                        "Failed container button handler for " + payload.buttonId() + ": " + e.getMessage());
            }
        });
    }
}

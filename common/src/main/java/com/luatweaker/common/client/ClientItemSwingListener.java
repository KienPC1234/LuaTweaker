package com.luatweaker.common.client;

import com.luatweaker.api.pal.Platform;
import com.luatweaker.common.content.registrar.ItemRegistrar;
import com.luatweaker.common.network.CommonNetworkHandler;
import dev.architectury.event.events.common.InteractionEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Forwards left-click air swings of Lua-registered items to the server.
 */
final class ClientItemSwingListener {

    private ClientItemSwingListener() {
    }

    static void register() {
        InteractionEvent.CLIENT_LEFT_CLICK_AIR.register(ClientItemSwingListener::onLeftClickAir);
    }

    private static void onLeftClickAir(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player == null || !Platform.isInitialized()) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty() && ItemRegistrar.BUILDER_BY_ITEM.containsKey(held.getItem())) {
            Platform.getNetwork().sendPayloadPacketToServer(CommonNetworkHandler.ITEM_SWING_CHANNEL, "");
        }
    }
}

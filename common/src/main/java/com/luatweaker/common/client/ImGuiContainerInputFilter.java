package com.luatweaker.common.client;

import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.common.client.gui.ImGuiScreenInput;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientScreenInputEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * Blocks vanilla container screen input while an ImGui overlay panel owns the
 * mouse or keyboard so clicks and typing do not leak through to inventory slots.
 */
final class ImGuiContainerInputFilter {

    private ImGuiContainerInputFilter() {
    }

    static void register() {
        ClientScreenInputEvent.MOUSE_CLICKED_PRE.register((client, screen, mouseX, mouseY, button) ->
                filterMouse(screen));
        ClientScreenInputEvent.MOUSE_RELEASED_PRE.register((client, screen, mouseX, mouseY, button) ->
                filterMouse(screen));
        ClientScreenInputEvent.MOUSE_DRAGGED_PRE.register((client, screen, mouseX, mouseY, button, dragX, dragY) ->
                filterMouse(screen));
        ClientScreenInputEvent.MOUSE_SCROLLED_PRE.register((client, screen, mouseX, mouseY, scrollX, scrollY) ->
                filterMouse(screen));
        ClientScreenInputEvent.KEY_PRESSED_PRE.register((client, screen, keyCode, scanCode, modifiers) ->
                filterKey(screen));
        ClientScreenInputEvent.KEY_RELEASED_PRE.register((client, screen, keyCode, scanCode, modifiers) ->
                filterKey(screen));
    }

    private static MinecraftClientPlatform platformOrNull() {
        IPlatformClient client = Platform.getClientOrNull();
        return client instanceof MinecraftClientPlatform platform ? platform : null;
    }

    private static EventResult filterMouse(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            return EventResult.pass();
        }
        MinecraftClientPlatform platform = platformOrNull();
        if (platform == null) {
            return EventResult.pass();
        }
        ImGuiScreenInput.syncCursor();
        return platform.imguiWantsMouseForGame() ? EventResult.interruptFalse() : EventResult.pass();
    }

    private static EventResult filterKey(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            return EventResult.pass();
        }
        MinecraftClientPlatform platform = platformOrNull();
        if (platform == null) {
            return EventResult.pass();
        }
        return platform.imguiWantsTextInput() ? EventResult.interruptFalse() : EventResult.pass();
    }
}

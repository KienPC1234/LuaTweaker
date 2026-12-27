package com.luatweaker.common.client.gui;

import com.luatweaker.common.client.gui.imgui.ImGuiManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * Shared keyboard/mouse helpers for Minecraft screens that host Dear ImGui.
 * Raw mouse/keyboard/character events are forwarded once by
 * {@code ImGuiInputHook}; screens only mirror the cursor and handle Escape.
 */
public final class ImGuiScreenInput {

    private ImGuiScreenInput() {
    }

    /** Mirrors the OS cursor position into ImGui before a mouse callback runs. */
    public static void syncCursor() {
        if (Minecraft.getInstance().mouseHandler != null) {
            ImGuiManager.syncMousePos(Minecraft.getInstance().mouseHandler.xpos(),
                    Minecraft.getInstance().mouseHandler.ypos());
        }
    }

    /**
     * Closes the screen on Escape.
     *
     * @return true when the screen was closed
     */
    public static boolean keyPressed(Screen screen, int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            screen.onClose();
            return true;
        }
        return false;
    }
}

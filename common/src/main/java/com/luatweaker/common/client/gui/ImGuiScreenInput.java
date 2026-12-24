package com.luatweaker.common.client.gui;

import com.luatweaker.common.client.gui.imgui.ImGuiManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * Shared keyboard/mouse forwarding for Minecraft screens that host Dear ImGui.
 * Keeps {@link GuiEditorScreen} and the Lua overlay on the same event path so
 * focus and close-key behavior cannot drift between them.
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
     * Forwards a key press to ImGui and closes the screen on Escape.
     *
     * @return true when the key was consumed by the screen itself
     */
    public static boolean keyPressed(Screen screen, int keyCode, int scanCode, int modifiers) {
        forwardKey(keyCode, scanCode, modifiers, GLFW.GLFW_PRESS);
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            screen.onClose();
            return true;
        }
        return false;
    }

    /** Forwards a key release to ImGui. */
    public static void keyReleased(int keyCode, int scanCode, int modifiers) {
        forwardKey(keyCode, scanCode, modifiers, GLFW.GLFW_RELEASE);
    }

    /** Forwards a typed character to ImGui. */
    public static void charTyped(char codePoint) {
        if (Minecraft.getInstance().getWindow() != null) {
            long window = Minecraft.getInstance().getWindow().getWindow();
            ImGuiManager.onChar(window, codePoint);
        }
    }

    private static void forwardKey(int keyCode, int scanCode, int modifiers, int action) {
        if (Minecraft.getInstance().getWindow() != null) {
            long window = Minecraft.getInstance().getWindow().getWindow();
            ImGuiManager.onKey(window, keyCode, scanCode, action, modifiers);
        }
    }
}

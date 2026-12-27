package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.client.ClientScreenFlash;
import com.luatweaker.client.ClientServiceImpl;
import com.luatweaker.client.TweenServiceImpl;
import com.luatweaker.common.LuaTweakerCommon;
import com.luatweaker.common.runservice.RunServiceDispatcher;
import com.luatweaker.common.runservice.ServerTickClock;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.core.signal.LuaSignalDispatcher;
import com.luatweaker.tasks.TaskPumpPolicy;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientRawInputEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.NotNull;

import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RELEASE;

public final class MinecraftClientEventListener {
    private MinecraftClientEventListener() {
    }

    public static void init() {
        ClientTickEvent.CLIENT_POST.register(client -> onClientTick());
        ClientGuiEvent.RENDER_HUD.register(MinecraftClientEventListener::onRenderHud);
        ClientGuiEvent.RENDER_POST.register((screen, guiGraphics, mouseX, mouseY, deltaTracker) -> {
            if (screen instanceof AbstractContainerScreen<?>) {
                renderContainerScreenPost(guiGraphics, mouseX, mouseY);
            }
        });
        ClientRawInputEvent.KEY_PRESSED.register((client, keyCode, scanCode, action, modifiers) -> {
            onInputKey(keyCode, action, modifiers);
            return EventResult.pass();
        });
        ClientRawInputEvent.MOUSE_CLICKED_PRE.register((client, button, action, mods) -> {
            onMouseButton(button, action, mods);
            return EventResult.pass();
        });
        ClientItemSwingListener.register();
        ClientExtraEventForwarder.init();
    }

    private static void renderContainerScreenPost(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        ILuaEngine engine = LuaTweakerCommon.getActiveEngine();
        if (engine == null) {
            return;
        }
        runImGuiFrame(engine, guiGraphics);
        IPlatformClient client = Platform.getClientOrNull();
        if (client instanceof MinecraftClientPlatform platform) {
            platform.drawCarriedItemOverlay(guiGraphics, mouseX, mouseY);
        }
    }

    public static void onClientTick() {
        ILuaEngine engine = LuaTweakerCommon.getActiveEngine();
        if (engine == null) {
            return;
        }
        // TweenService.Play registers tweens; they only advance when ticked on the client.
        TweenServiceImpl.tickAll(
                ServerTickClock.NOMINAL_DELTA_SECONDS);
        boolean hasLocalServer = Platform.isInitialized() && Platform.getContent().hasLocalServer();
        if (!TaskPumpPolicy.pumpFromClientTick(hasLocalServer)) {
            return;
        }
        LuaTweakerCommon.tickActiveEngineTasks();
        RunServiceDispatcher.fire(
                engine, "Stepped", ServerTickClock.NOMINAL_DELTA_SECONDS);
        RunServiceDispatcher.fire(
                engine, "Heartbeat", ServerTickClock.NOMINAL_DELTA_SECONDS);
    }

    public static void onInputKey(int keyCode, int action, int modifiers) {
        boolean pressed = action == GLFW_PRESS;
        boolean released = action == GLFW_RELEASE;
        if (pressed || released) {
            updateKeyState(keyCode, pressed);
        }
        forwardKeySignal(keyCode, action, modifiers, pressed, released);
    }

    public static void onMouseButton(int button, int action, int modifiers) {
        boolean pressed = action == GLFW_PRESS;
        boolean released = action == GLFW_RELEASE;
        if (pressed || released) {
            updateMouseState(button, pressed);
        }
        forwardMouseSignal(button, action, modifiers, pressed, released);
    }

    private static void forwardKeySignal(int keyCode, int action, int modifiers,
                                         boolean pressed, boolean released) {
        ILuaEngine engine = LuaTweakerCommon.getActiveEngine();
        if (engine == null || !(pressed || released)) {
            return;
        }
        boolean gameProcessed = Minecraft.getInstance().screen != null;
        String signalName = pressed ? "InputBegan" : "InputEnded";
        UserInputDispatcher.fire(engine, signalName, UserInputDispatcher.TYPE_KEY,
                keyCode, action, modifiers, gameProcessed);
    }

    private static void forwardMouseSignal(int button, int action, int modifiers,
                                           boolean pressed, boolean released) {
        ILuaEngine engine = LuaTweakerCommon.getActiveEngine();
        if (engine == null || !(pressed || released)) {
            return;
        }
        boolean gameProcessed = Minecraft.getInstance().screen != null;
        String signalName = pressed ? "InputBegan" : "InputEnded";
        UserInputDispatcher.fire(engine, signalName, UserInputDispatcher.TYPE_MOUSE,
                button, action, modifiers, gameProcessed);
    }

    private static void updateKeyState(int keyCode, boolean pressed) {
        Object service = LuaServiceRegistry.get("ClientService");
        if (service instanceof ClientServiceImpl clientService) {
            clientService.onKeyPress(keyCode, pressed);
        }
    }

    private static void updateMouseState(int button, boolean pressed) {
        Object service = LuaServiceRegistry.get("ClientService");
        if (service instanceof ClientServiceImpl clientService) {
            clientService.onMouseButton(button, pressed);
        }
    }

    public static void onRenderHud(@NotNull GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        float deltaTicks = deltaTracker.getGameTimeDeltaPartialTick(false);
        ILuaEngine engine = LuaTweakerCommon.getActiveEngine();
        if (engine == null) {
            return;
        }
        IPlatformClient client = Platform.getClientOrNull();
        if (client instanceof MinecraftClientPlatform platform) {
            RenderFirewall.run(() -> platform.processShaderPostChain(deltaTicks),
                    () -> "Shader post-chain processing failed");
        }
        MinecraftGuiService.setGraphics(guiGraphics);
        try {
            RenderFirewall.run(() -> fireHudSignal(engine, deltaTicks),
                    () -> "GuiService.OnRenderHUD dispatch failed");
        } finally {
            MinecraftGuiService.clearGraphics();
        }
        drawScreenFlash(guiGraphics);
        Screen activeScreen = Minecraft.getInstance().screen;
        if (activeScreen == null) {
            runImGuiFrame(engine, guiGraphics);
        }
    }

    private static void drawScreenFlash(@NotNull GuiGraphics graphics) {
        int flashColor = ClientScreenFlash.currentColor();
        if (flashColor == 0) {
            return;
        }
        int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        graphics.fill(0, 0, width, height, flashColor);
    }

    private static void fireHudSignal(@NotNull ILuaEngine engine, float deltaTicks) {
        LuaSignalDispatcher.fireNumber(engine, "GuiService", "OnRenderHUD", deltaTicks);
    }

    public static void renderImGuiFrameFromScreen(@NotNull ILuaEngine engine, @NotNull GuiGraphics graphics) {
        runImGuiFrame(engine, graphics);
    }

    private static void runImGuiFrame(@NotNull ILuaEngine engine, @NotNull GuiGraphics graphics) {
        IPlatformClient client = Platform.getClientOrNull();
        if (!(client instanceof MinecraftClientPlatform platform)) {
            return;
        }
        ImGuiNativeGuard.run(() -> drawImGuiFrame(platform, engine, graphics),
                failure -> LuaTweakerLog.get().debug(LogStage.SYSTEM,
                        "ImGui.OnFrame dispatch failed: " + failure.getMessage()));
    }

    private static void drawImGuiFrame(@NotNull MinecraftClientPlatform platform, @NotNull ILuaEngine engine,
                                       @NotNull GuiGraphics graphics) {
        platform.imguiBeginFrame();
        if (!platform.imguiIsFrameOpen()) {
            return;
        }
        try {
            RenderFirewall.run(() -> fireImGuiSignal(engine), () -> "ImGui.OnFrame dispatch failed");
        } finally {
            platform.imguiEndFrame();
            platform.flushImGuiItems(graphics);
        }
    }

    private static void fireImGuiSignal(@NotNull ILuaEngine engine) {
        LuaSignalDispatcher.fire(engine, "ImGui", "OnFrame");
    }
}

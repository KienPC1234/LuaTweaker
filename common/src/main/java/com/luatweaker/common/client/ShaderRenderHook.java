package com.luatweaker.common.client;

import com.luatweaker.client.ShaderServiceImpl;
import com.mojang.math.Axis;
import dev.architectury.event.events.client.ClientGuiEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.NotNull;

public final class ShaderRenderHook {
    private static final double MIN_EFFECT_STRENGTH = 0.0;
    private static final double MAX_LETTERBOX_RATIO = 0.4;
    private static final double PULSE_PERIOD_MS = 300.0;
    private static final int BLOOD_ARGB = 0xFF660000;
    private static final int FROST_ARGB = 0xFFBFD9FF;
    private static final double BLOOD_BOTTOM_RATIO = 0.25;
    private static final double BLOOD_BOTTOM_ALPHA = 0.7;
    private static final float HURT_HEALTH_RATIO = 0.35f;
    private static final float EDGE_BAND_RATIO = 0.18f;
    private static final int MIN_EDGE_BAND = 16;

    private ShaderRenderHook() {}

    public static void init() {
        ClientGuiEvent.RENDER_HUD.register((graphics, partialTick) -> onRenderGui(graphics));
    }

    public static void onRenderGui(GuiGraphics graphics) {
        RenderFirewall.run(() -> drawShaderOverlays(graphics), () -> "Shaders overlay hook failed");
    }

    public static void drawShaderOverlays(@NotNull GuiGraphics graphics) {
        int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        long nowMs = System.currentTimeMillis();
        drawFade(graphics, width, height, nowMs);
        drawTint(graphics, width, height);
        drawLetterbox(graphics, width, height);
        drawVignette(graphics, width, height);
        drawPulse(graphics, width, height, nowMs);
        drawFrost(graphics, width, height);
        drawBlood(graphics, width, height);
    }

    private static void drawFade(@NotNull GuiGraphics graphics, int width, int height, long nowMs) {
        int fade = ShaderServiceImpl.getFadeArgb(nowMs);
        if (fade != 0) {
            graphics.fill(0, 0, width, height, fade);
        }
    }

    private static void drawTint(@NotNull GuiGraphics graphics, int width, int height) {
        double tintStrength = ShaderServiceImpl.getTintStrength();
        if (tintStrength > MIN_EFFECT_STRENGTH) {
            graphics.fill(0, 0, width, height,
                    withAlpha(ShaderServiceImpl.getTintArgb(), tintStrength));
        }
    }

    private static void drawLetterbox(@NotNull GuiGraphics graphics, int width, int height) {
        double letterbox = ShaderServiceImpl.getLetterboxHeight();
        if (letterbox <= MIN_EFFECT_STRENGTH) {
            return;
        }
        int bar = (int) (height * Math.min(MAX_LETTERBOX_RATIO, letterbox));
        if (bar > 0) {
            graphics.fill(0, 0, width, bar, 0xFF000000);
            graphics.fill(0, height - bar, width, height, 0xFF000000);
        }
    }

    private static void drawVignette(@NotNull GuiGraphics graphics, int width, int height) {
        double vignette = ShaderServiceImpl.getVignetteStrength();
        if (vignette > MIN_EFFECT_STRENGTH) {
            drawEdgeGradient(graphics, width, height, ShaderServiceImpl.getVignetteArgb(), vignette);
        }
    }

    private static void drawPulse(@NotNull GuiGraphics graphics, int width, int height, long nowMs) {
        double pulse = ShaderServiceImpl.getPulseStrength();
        if (pulse <= MIN_EFFECT_STRENGTH || !isPlayerHurt(Minecraft.getInstance())) {
            return;
        }
        double beat = 0.5 + 0.5 * Math.sin(nowMs / PULSE_PERIOD_MS);
        drawEdgeGradient(graphics, width, height, ShaderServiceImpl.getPulseArgb(), pulse * beat);
    }

    private static void drawFrost(@NotNull GuiGraphics graphics, int width, int height) {
        double frost = ShaderServiceImpl.getFrostStrength();
        if (frost > MIN_EFFECT_STRENGTH) {
            drawEdgeGradient(graphics, width, height, FROST_ARGB, frost);
        }
    }

    private static void drawBlood(@NotNull GuiGraphics graphics, int width, int height) {
        double blood = ShaderServiceImpl.getBloodStrength();
        if (blood <= MIN_EFFECT_STRENGTH) {
            return;
        }
        drawEdgeGradient(graphics, width, height, BLOOD_ARGB, blood);
        int bottom = (int) (height * BLOOD_BOTTOM_RATIO);
        int transparent = BLOOD_ARGB & 0x00FFFFFF;
        int solid = withAlpha(BLOOD_ARGB, blood * BLOOD_BOTTOM_ALPHA);
        if (solid != 0) {
            graphics.fillGradient(0, height - bottom, width, height, transparent, solid);
        }
    }

    private static boolean isPlayerHurt(@NotNull Minecraft minecraft) {
        return minecraft.player != null && minecraft.level != null
                && minecraft.player.getHealth() < minecraft.player.getMaxHealth() * HURT_HEALTH_RATIO;
    }

    /**
     * Smooth 4-edge gradient vignette using hardware-interpolated {@code fillGradient}.
     * Rotates the pose matrix for left/right edges so no extra textures or raw GL calls
     * are needed, keeping rendering compatible with Iris and ImGui overlays.
     */
    private static void drawEdgeGradient(@NotNull GuiGraphics graphics, int width, int height,
                                         int argb, double strength) {
        int opaque = withAlpha(argb, strength);
        if (opaque == 0) {
            return;
        }
        int clear = argb & 0x00FFFFFF;
        int band = Math.max(MIN_EDGE_BAND, Math.round(Math.min(width, height) * EDGE_BAND_RATIO));

        // Top and bottom vertical gradients
        graphics.fillGradient(0, 0, width, band, opaque, clear);
        graphics.fillGradient(0, height - band, width, height, clear, opaque);

        // Left edge: rotate +90deg around (0, 0) so local +Y maps to screen -X
        graphics.pose().pushPose();
        graphics.pose().translate(band, 0.0f, 0.0f);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(90.0f));
        graphics.fillGradient(0, 0, height, band, clear, opaque);
        graphics.pose().popPose();

        // Right edge: rotate -90deg around (width - band, height) so local +Y maps to screen +X
        graphics.pose().pushPose();
        graphics.pose().translate(width - band, height, 0.0f);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(-90.0f));
        graphics.fillGradient(0, 0, height, band, clear, opaque);
        graphics.pose().popPose();
    }

    private static int withAlpha(int argb, double strength) {
        int alpha = (int) (255.0 * Math.min(1.0, Math.max(0.0, strength)));
        if (alpha == 0) {
            return 0;
        }
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}

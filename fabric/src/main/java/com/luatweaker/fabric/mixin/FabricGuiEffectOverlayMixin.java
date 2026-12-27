package com.luatweaker.fabric.mixin;

import com.google.common.collect.Ordering;
import com.luatweaker.common.content.registrar.MobEffectRegistrar;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Draws custom Lua effect icon textures over the vanilla HUD effect icons on Fabric. */
@Mixin(Gui.class)
public class FabricGuiEffectOverlayMixin {

    private static final int BASE_Y = 1;
    private static final int DEMO_Y_OFFSET = 15;
    private static final int HUD_STEP = 25;
    private static final int HUD_HARMFUL_ROW_STEP = 26;
    private static final int ICON_OFFSET = 3;
    private static final int ICON_SIZE = 18;
    private static final int BLINK_WINDOW_TICKS = 200;
    private static final float BLINK_DIVISOR_TEN = 10.0F;
    private static final float BLINK_DIVISOR_FIVE = 5.0F;
    private static final float BLINK_HALF = 0.5F;
    private static final float BLINK_QUARTER = 0.25F;
    private static final float PI_FLOAT = (float) Math.PI;

    @Inject(method = "renderEffects(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("RETURN"))
    void customEffectIcons(GuiGraphics graphics, DeltaTracker deltaTracker,
                           CallbackInfo ci) {
        Objects.requireNonNull(deltaTracker, "deltaTracker");
        Objects.requireNonNull(ci, "callbackInfo");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        Collection<MobEffectInstance> active = minecraft.player.getActiveEffects();
        if (active.isEmpty()) {
            return;
        }
        Screen screen = minecraft.screen;
        if (screen instanceof EffectRenderingInventoryScreen<?> inventory && inventory.canSeeEffects()) {
            return;
        }
        List<MobEffectInstance> ordered = Ordering.<MobEffectInstance>natural().reverse().sortedCopy(active);
        drawCustomIcons(graphics, ordered, minecraft.isDemo());
    }

    private static void drawCustomIcons(GuiGraphics graphics, List<MobEffectInstance> effects, boolean demo) {
        int beneficial = 0;
        int harmful = 0;
        for (MobEffectInstance instance : effects) {
            if (!instance.showIcon()) {
                continue;
            }
            int x = graphics.guiWidth();
            int y = BASE_Y + (demo ? DEMO_Y_OFFSET : 0);
            if (instance.getEffect().value().isBeneficial()) {
                beneficial++;
                x -= HUD_STEP * beneficial;
            } else {
                harmful++;
                x -= HUD_STEP * harmful;
                y += HUD_HARMFUL_ROW_STEP;
            }
            drawOverlay(graphics, instance, x, y);
        }
    }

    private static void drawOverlay(GuiGraphics graphics, MobEffectInstance instance, int x, int y) {
        ResourceLocation texture = MobEffectRegistrar.textureLocationFor(instance.getEffect().value());
        if (texture == null) {
            return;
        }
        float alpha = instance.isAmbient() ? 1.0F : blinkAlpha(instance);
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(texture, x + ICON_OFFSET, y + ICON_OFFSET, 0.0F, 0.0F,
                ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static float blinkAlpha(MobEffectInstance instance) {
        if (!instance.endsWithin(BLINK_WINDOW_TICKS)) {
            return 1.0F;
        }
        int duration = instance.getDuration();
        int phase = 10 - duration / 20;
        float base = Mth.clamp(duration / BLINK_DIVISOR_TEN / BLINK_DIVISOR_FIVE * BLINK_HALF,
                0.0F, BLINK_HALF);
        float pulse = Mth.clamp(phase / BLINK_DIVISOR_TEN * BLINK_QUARTER, 0.0F, BLINK_QUARTER);
        return base + Mth.cos(duration * PI_FLOAT / BLINK_DIVISOR_FIVE) * pulse;
    }
}

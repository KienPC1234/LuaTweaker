package com.luatweaker.fabric.mixin;

import com.luatweaker.common.content.registrar.MobEffectRegistrar;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws custom Lua effect icon textures in the inventory effects list on Fabric. */
@Mixin(EffectRenderingInventoryScreen.class)
public class FabricEffectInventoryOverlayMixin {

    private static final int WIDE_X_OFFSET = 6;
    private static final int SMALL_X_OFFSET = 7;
    private static final int ICON_Y_OFFSET = 7;
    private static final int ICON_SIZE = 18;

    @Inject(method = "renderIcons(Lnet/minecraft/client/gui/GuiGraphics;IILjava/lang/Iterable;Z)V",
            at = @At("RETURN"))
    void customInventoryIcons(GuiGraphics graphics, int x, int rowHeight,
                              Iterable<MobEffectInstance> effects, boolean wide,
                              CallbackInfo ci) {
        java.util.Objects.requireNonNull(ci, "callbackInfo");
        int y = ((InventoryTopPosAccessor) (Object) this).luatweakerTopPos();
        int iconX = x + (wide ? WIDE_X_OFFSET : SMALL_X_OFFSET);
        for (MobEffectInstance instance : effects) {
            if (!instance.showIcon()) {
                continue;
            }
            ResourceLocation texture = MobEffectRegistrar.textureLocationFor(instance.getEffect().value());
            if (texture != null) {
                graphics.blit(texture, iconX, y + ICON_Y_OFFSET, 0.0F, 0.0F,
                        ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
            }
            y += rowHeight;
        }
    }
}

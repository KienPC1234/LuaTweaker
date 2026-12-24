package com.luatweaker.fabric.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads {@code topPos} from inventory screens without touching the inherited field directly. */
@FunctionalInterface
@Mixin(AbstractContainerScreen.class)
public interface InventoryTopPosAccessor {

    @Accessor("topPos")
    int luatweakerTopPos();
}

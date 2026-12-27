package com.luatweaker.common.entity;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Item-stack NBT transfer primitives stay safe when no live player is attached. */
class MinecraftPlayerItemNbtTest {

    private static MinecraftPlayerWrapper noPlayer() {
        return new MinecraftPlayerWrapper(null);
    }

    @Test
    void inventorySlotNbtReadWithoutPlayerIsNil() {
        Assertions.assertNull(noPlayer().getInventorySlotNbt(0),
                "reading inventory slot NBT without a player must return nil");
    }

    @Test
    void inventorySlotNbtWriteWithoutPlayerFails() {
        Assertions.assertFalse(noPlayer().applyInventorySlotNbt(0, "{}"),
                "writing inventory slot NBT without a player must fail");
    }

    @Test
    void carriedNbtReadWithoutPlayerIsNil() {
        Assertions.assertNull(noPlayer().getCarriedItemNbt(),
                "reading carried NBT without a player must return nil");
    }

    @Test
    void carriedNbtWriteWithoutPlayerFails() {
        Assertions.assertFalse(noPlayer().applyCarriedItemNbt("{}"),
                "writing carried NBT without a player must fail");
    }

    @Test
    void carriedInfoReadWithoutPlayerIsNil() {
        Assertions.assertNull(noPlayer().getCarriedItem(),
                "reading carried stack info without a player must return nil");
    }

    @Test
    void giveItemStackNbtWithoutPlayerFails() {
        Assertions.assertFalse(noPlayer().giveItemStackNbt("{}"),
                "giving an item stack without a player must fail");
    }
}

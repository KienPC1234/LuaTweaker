package com.luatweaker.common.entity;

import net.minecraft.world.inventory.ClickType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Container primitives on a player without a live Minecraft world stay safe and parse click types. */
class MinecraftPlayerContainerTest {

    private static MinecraftPlayerWrapper noPlayer() {
        return new MinecraftPlayerWrapper(null);
    }

    @Test
    void nullPlayerHasNoContainerSlots() {
        Assertions.assertEquals(0, noPlayer().getContainerSlotCount(),
                "a wrapper with no player must report zero container slots");
    }

    @Test
    void nullPlayerRejectsContainerClick() {
        Assertions.assertFalse(noPlayer().clickContainerSlot(0, 0, "PICKUP"),
                "a wrapper with no player must refuse container clicks");
    }

    @Test
    void pickupClickTypeIsCaseInsensitive() {
        Assertions.assertSame(ClickType.PICKUP, MinecraftPlayerWrapper.parseClickType(" pickup "),
                "click types must accept surrounding spaces and lowercase");
    }

    @Test
    void quickMoveClickTypeResolves() {
        Assertions.assertSame(ClickType.QUICK_MOVE, MinecraftPlayerWrapper.parseClickType("QUICK_MOVE"),
                "QUICK_MOVE must resolve to the vanilla click type");
    }

    @Test
    void unknownClickTypeIsNull() {
        Assertions.assertNull(MinecraftPlayerWrapper.parseClickType("NOT_A_CLICK"),
                "unknown click types must be rejected instead of guessed");
    }

    @Test
    void nullClickTypeIsNull() {
        Assertions.assertNull(MinecraftPlayerWrapper.parseClickType(null),
                "null click types must be rejected instead of guessed");
    }

    @Test
    void nullPlayerInventorySlotReadReturnsNil() {
        Assertions.assertNull(noPlayer().getInventorySlot(0),
                "reading an inventory slot without a player must return nil");
    }

    @Test
    void nullPlayerInventoryListIsEmpty() {
        Assertions.assertTrue(noPlayer().getInventory().isEmpty(),
                "listing inventory without a player must return an empty list");
    }

    @Test
    void nullPlayerInventoryWritesAreSafeNoOps() {
        MinecraftPlayerWrapper player = noPlayer();
        Assertions.assertDoesNotThrow(() -> {
            player.setInventorySlot(0, "minecraft:stone", 4);
            player.setInventorySlot(0, "minecraft:air", 0);
            player.setInventorySlot(0, "", 0);
            player.setInventorySlot(-1, "minecraft:stone", 1);
        }, "inventory writes without a player must be safe no-ops");
    }
}

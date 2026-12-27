package com.luatweaker.api.entity;

import com.luatweaker.api.annotation.LuaDefault;
import com.luatweaker.api.annotation.LuaDoc;
import com.luatweaker.api.doc.LuaDocFragments;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

@LuaDoc(description = "Represents a Minecraft player entity wrapper with messaging, inventory, and stats interaction.")
public interface IPlayer extends IEntity, IPlayerExtras {
    @LuaDoc(description = "Sends a chat message to the player.", params = {"message: string"})
    @Override
    void sendMessage(String message);

    @LuaDoc(description = "Displays an action bar message (above hotbar) to the player.", params = {"message: string"})
    void sendActionBar(String message);

    @LuaDoc(description = "Returns the player's username.", returnType = LuaDocFragments.Types.STRING)
    @Override
    String getName();

    @LuaDoc(description = "Returns the player's UUID string.", returnType = LuaDocFragments.Types.STRING)
    @Override
    String getUuid();

    @LuaDoc(description = "Checks if the player is currently sneaking (holding Shift).", returnType = "boolean")
    @Override
    boolean isSneaking();

    @LuaDoc(description = "Checks if the player is in Creative Mode.", returnType = "boolean")
    boolean isCreative();

    @LuaDoc(description = "Gives an item to the player inventory.", params = {LuaDocFragments.Content.ITEM_ID, LuaDocFragments.Content.COUNT_INTEGER})
    void giveItem(String itemId, @LuaDefault("1") int count);

    @LuaDoc(description = "Gives experience points to the player.", params = {"exp: integer"})
    void giveExperience(int exp);

    @LuaDoc(description = "Applies a potion effect to the player.", params = {"effectId: MobEffectId", "durationTicks: integer", "amplifier: integer"})
    @Override
    void addEffect(String effectId, @LuaDefault("200") int durationTicks, @LuaDefault("0") int amplifier);

    @LuaDoc(description = "Plays a sound event at the player's position. e.g. player:playSound('luatweaker:ruby_equip') or player:playSound('minecraft:entity.experience_orb.pickup', 1.0, 1.0)",
            params = {"soundId: SoundId — ResourceLocation of sound event", "volume: number (optional, default 1.0)", "pitch: number (optional, default 1.0)"})
    @Override
    void playSound(String soundId, @LuaDefault("1.0") float volume, @LuaDefault("1.0") float pitch);

    @LuaDoc(description = "Returns item ID held in main hand.", returnType = LuaDocFragments.Types.STRING)
    default String getMainHandItem() { return "minecraft:air"; }

    @LuaDoc(description = "Returns the dimension ID the player is currently in (e.g. 'minecraft:overworld').", returnType = LuaDocFragments.Types.STRING)
    @Override
    default String getDimension() { return "minecraft:overworld"; }

    @LuaDoc(description = "Returns item ID held in off hand.", returnType = LuaDocFragments.Types.STRING)
    default String getOffHandItem() { return "minecraft:air"; }

    @LuaDoc(description = "Sets item held in main hand.", params = {LuaDocFragments.Content.ITEM_ID, LuaDocFragments.Content.COUNT_INTEGER})
    default void setMainHandItem(String itemId, @LuaDefault("1") int count) {}

    @LuaDoc(description = "Clears all items from the player's inventory.")
    default void clearInventory() {}

    @LuaDoc(
        description = "Lists every non-empty inventory slot as a table of {Slot, Id, Count, Name?, Damage?}. Slot is the raw inventory index (0-based).",
        returnType = "table"
    )
    default List<Map<String, Object>> getInventory() { return List.of(); }

    @LuaDoc(
        description = "Counts how many of the item the player carries (all inventory slots, including armor and offhand).",
        params = {LuaDocFragments.Content.ITEM_ID},
        returnType = LuaDocFragments.Types.INTEGER
    )
    default int countItem(String itemId) { return 0; }

    @LuaDoc(
        description = "Removes up to count of the item from the inventory and returns how many were actually removed.",
        params = {LuaDocFragments.Content.ITEM_ID, LuaDocFragments.Content.COUNT_INTEGER},
        returnType = LuaDocFragments.Types.INTEGER
    )
    default int removeItem(String itemId, @LuaDefault("1") int count) { return 0; }

    @LuaDoc(description = "Drops specified item from the player.", params = {LuaDocFragments.Content.ITEM_ID, LuaDocFragments.Content.COUNT_INTEGER})
    default void dropItem(String itemId, @LuaDefault("1") int count) {}

    @LuaDoc(description = "Returns current hunger / food level.", returnType = LuaDocFragments.Types.INTEGER)
    default int getFoodLevel() { return 20; }

    @LuaDoc(description = "Sets hunger / food level.", params = {"level: integer"})
    default void setFoodLevel(int level) {}

    @LuaDoc(description = "Displays title and subtitle on player screen.", params = {"title: string", "subtitle: string", "fadeIn: integer", "stay: integer", "fadeOut: integer"})
    default void sendTitle(String title, String subtitle, @LuaDefault("10") int fadeInTicks, @LuaDefault("70") int stayTicks, @LuaDefault("20") int fadeOutTicks) {}
    default void sendTitle(String title, String subtitle) { sendTitle(title, subtitle, 10, 70, 20); }

    @LuaDoc(description = "Heals the player by specified health amount.", params = {"amount: number"})
    @Override
    default void heal(float amount) { setHealth(Math.min(getMaxHealth(), getHealth() + Math.max(0, amount))); }

    @LuaDoc(description = "Feeds the player by adding food and saturation points.", params = {"foodAmount: integer", "saturation: number"})
    default void feed(int foodAmount, @LuaDefault("1.0") float saturation) {}

    @LuaDoc(description = "Teleports player to target coordinates.", params = {"x: number", "y: number", "z: number"})
    @Override
    default void teleport(double x, double y, double z) {}

    @LuaDoc(description = "Synchronizes a custom data value to the player's client for client-side HUD/scripts.", params = {"key: string", "value: any"})
    default void syncCustomData(String key, Object value) {}

    @LuaDoc(description = "Opens a custom canvas screen on the player's client.", params = {"screenId: string", "[title: string]"})
    default void openScreen(String screenId, @LuaDefault("") String title) {}

    @LuaDoc(description = "Closes any custom canvas screen on the player's client.")
    default void closeScreen() {}

    @LuaDoc(description = "Returns item stack data at inventory slot (0-based) as table {Slot, Id, Count, Name?, Damage?} or nil.", params = {LuaDocFragments.Common.SLOT_INTEGER}, returnType = "table | nil")
    default @Nullable Map<String, Object> getInventorySlot(int slot) { return null; }

    @LuaDoc(description = "Sets item stack in player inventory slot (0-based).", params = {LuaDocFragments.Common.SLOT_INTEGER, LuaDocFragments.Content.ITEM_ID, "[count: integer]"})
    default void setInventorySlot(int slot, @NotNull String itemId, @LuaDefault("1") int count) {}

    @LuaDoc(
        description = "Returns the full item stack in an inventory slot (0-based) as SNBT, or nil when empty. "
                    + "Preserves components/NBT; feed the string back to ApplyInventorySlotNbt or GiveItemStackNbt.",
        params = {LuaDocFragments.Common.SLOT_INTEGER}, returnType = "string | nil"
    )
    default @Nullable String getInventorySlotNbt(int slot) { return null; }

    @LuaDoc(
        description = "Writes a full item stack from SNBT into an inventory slot (0-based); blank, '{}' or air clears "
                    + "the slot. Returns false for an invalid slot or malformed NBT.",
        params = {LuaDocFragments.Common.SLOT_INTEGER, "nbt: string"}, returnType = LuaDocFragments.Types.BOOLEAN
    )
    default boolean applyInventorySlotNbt(int slot, @NotNull String nbt) { return false; }

    @LuaDoc(
        description = "Returns the stack currently carried by the open container menu cursor as SNBT, or nil when "
                    + "empty. Preserves components/NBT.",
        returnType = "string | nil"
    )
    default @Nullable String getCarriedItemNbt() { return null; }

    @LuaDoc(
        description = "Sets the open container menu's carried stack from SNBT (blank, '{}' or air clears it) and "
                    + "broadcasts the change on the server. Returns false for malformed NBT or no open menu.",
        params = {"nbt: string"}, returnType = LuaDocFragments.Types.BOOLEAN
    )
    default boolean applyCarriedItemNbt(@NotNull String nbt) { return false; }

    @LuaDoc(
        description = "Returns the stack carried by the open container menu cursor as {Id, Count, Name?, Damage?}, or nil when empty.",
        returnType = "table | nil"
    )
    default @Nullable Map<String, Object> getCarriedItem() { return null; }

    @LuaDoc(
        description = "Adds a full item stack from SNBT to the player's inventory (overflow drops at the player) and "
                    + "broadcasts the change. Returns false for malformed/empty NBT or a missing player.",
        params = {"nbt: string"}, returnType = LuaDocFragments.Types.BOOLEAN
    )
    default boolean giveItemStackNbt(@NotNull String nbt) { return false; }

    @LuaDoc(
        description = "Returns the number of slots in the player's open container menu (container slots plus player "
                    + "inventory slots), or 0 when unavailable.",
        returnType = LuaDocFragments.Types.INTEGER
    )
    default int getContainerSlotCount() { return 0; }

    @LuaDoc(
        description = "Clicks one slot (0-based) of the player's open container menu using vanilla click rules. "
                    + "clickType: PICKUP, QUICK_MOVE, SWAP, CLONE, THROW, PICKUP_ALL, QUICK_CRAFT. "
                    + "Server side applies the click and broadcasts menu changes; client side predicts it locally "
                    + "(call it before forwarding the intent over Network, like vanilla does). Returns false when "
                    + "the player/menu is missing, the slot is out of range, or the click type is unknown.",
        params = {"slotIndex: integer (0-based)", "button: integer", "clickType: string"},
        returnType = LuaDocFragments.Types.BOOLEAN
    )
    default boolean clickContainerSlot(int slotIndex, int button, @NotNull String clickType) { return false; }

    @LuaDoc(description = "Returns true when this player is a fake/simulated player (via Architectury PlayerHooks).", returnType = "boolean")
    default boolean isFake() { return false; }
}

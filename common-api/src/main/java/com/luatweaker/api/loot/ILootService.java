package com.luatweaker.api.loot;

import com.luatweaker.api.annotation.LuaDefault;
import com.luatweaker.api.annotation.LuaDoc;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

@LuaDoc(description = "Service for manipulating loot tables: mob drops, chest loot, fishing, block drops.")
public interface ILootService {

    /** Removal wildcard matching every dropped item for a mob/block target. */
    String WILDCARD_ITEM = "*";

    @LuaDoc(
        description = "Add or modify a mob drop.",
        params = {"entityId: EntityId - entity type ID (e.g. 'minecraft:zombie')",
                  "itemId: ItemId - item to drop (e.g. 'minecraft:diamond')",
                  "options: table - {chance, minCount, maxCount, lootingBonus}"}
    )
    void addMobDrop(
            @NotNull String entityId,
            @NotNull String itemId,
            double chance,
            @LuaDefault("1") int minCount,
            @LuaDefault("1") int maxCount,
            @LuaDefault("0") int lootingBonus
    );

    @LuaDoc(
        description = "Remove a specific drop from a mob's loot table.",
        params = {"entityId: EntityId - entity type ID", "itemId: ItemId - item to remove"},
        returnType = "boolean"
    )
    boolean removeMobDrop(@NotNull String entityId, @NotNull String itemId);

    @LuaDoc(
        description = "Add loot to a chest/container loot table.",
        params = {"tableId: string - loot table path (e.g. 'minecraft:chests/simple_dungeon')",
                  "itemId: ItemId - item to add",
                  "chance: number - drop chance (0.0-1.0)",
                  "minCount: number", "maxCount: number"}
    )
    void addChestLoot(
            @NotNull String tableId,
            @NotNull String itemId,
            double chance,
            @LuaDefault("1") int minCount,
            @LuaDefault("1") int maxCount
    );

    @LuaDoc(
        description = "Remove an item from a chest loot table.",
        params = {"tableId: string", "itemId: ItemId"},
        returnType = "boolean"
    )
    boolean removeChestLoot(@NotNull String tableId, @NotNull String itemId);

    @LuaDoc(
        description = "Set the drop for a block when broken.",
        params = {"blockId: BlockId - block ID",
                  "itemId: ItemId - item to drop",
                  "fortuneBonus: number - extra per Fortune level",
                  "silkTouchDrop: string - alternative drop with Silk Touch (nil for same)"}
    )
    void setBlockDrop(
            @NotNull String blockId,
            @NotNull String itemId,
            @LuaDefault("0") int fortuneBonus,
            @LuaDefault("") @Nullable String silkTouchDrop
    );

    @LuaDoc(
        description = "Remove one item from a block's drops (pending additions and runtime drops on supported loaders).",
        params = {"blockId: BlockId - block ID", "itemId: ItemId - item to remove"},
        returnType = "boolean"
    )
    boolean removeBlockDrop(@NotNull String blockId, @NotNull String itemId);

    @LuaDoc(
        description = "Suppress every drop of a mob, including vanilla drops on supported loaders.",
        params = {"entityId: EntityId - entity type ID"}
    )
    default void clearMobDrops(@NotNull String entityId) {
        removeMobDrop(entityId, WILDCARD_ITEM);
    }

    @LuaDoc(
        description = "Suppress every drop of a block and remove its pending block drop override.",
        params = {"blockId: BlockId - block ID"}
    )
    default void clearBlockDrops(@NotNull String blockId) {
        removeBlockDrop(blockId, WILDCARD_ITEM);
    }

    @LuaDoc(
        description = "Add an item to the fishing loot table.",
        params = {"itemId: ItemId", "chance: number", "category: string - 'FISH', 'JUNK', or 'TREASURE'"}
    )
    void addFishingLoot(
            @NotNull String itemId,
            double chance,
            @LuaDefault("TREASURE") @NotNull String category
    );

    @LuaDoc(
        description = "Get all pending loot modifications as a summary.",
        returnType = "table"
    )
    @NotNull
    Map<String, Object> getModifications();

    @LuaDoc(
        description = "Clear all pending loot modifications."
    )
    void clearAll();
}

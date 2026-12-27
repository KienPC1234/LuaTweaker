package com.luatweaker.interaction;

import com.luatweaker.api.interaction.IInteractableBlock;
import com.luatweaker.api.interaction.IInteractableItem;
import com.luatweaker.api.pal.IPlatformTransfer;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaFunction;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

import java.util.List;
import java.util.Map;

/**
 * Lua-facing container handle for {@code World:GetContainer(pos)}.
 * Exposes slot reads, extraction and insertion through the same block
 * capability primitives used by the rest of the interaction module.
 */
final class WorldContainerBinding {

    private WorldContainerBinding() {
    }

    static void bindWorkspaceContainer(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("GetContainer", args -> {
            InteractionBindingSupport.CoordinateArgs coords =
                    InteractionParse.readCoordinates(args, "World:GetContainer");
            if (coords == null) {
                return engine.nilValue();
            }
            IInteractableBlock block = Platform.getInteraction().getInteractableBlock(
                    coords.dimension(), coords.x(), coords.y(), coords.z());
            return block != null ? wrap(engine, block) : engine.nilValue();
        });
        workspaceTable.rawset("getContainer", workspaceTable.rawget("GetContainer"));
    }

    private static ILuaTable wrap(ILuaEngine engine, IInteractableBlock block) {
        ILuaTable table = engine.createTable();
        bindPair(table, "GetSlot", args -> getSlot(engine, block, args));
        bindPair(table, "GetSlots", args -> getSlots(engine, block, args));
        bindPair(table, "ExtractItem", args -> extractItem(engine, block, args));
        bindPair(table, "InsertItem", args -> insertItem(engine, block, args));
        return table;
    }

    private static void bindPair(ILuaTable table, String name, ILuaFunction fn) {
        table.rawset(name, fn);
        table.rawset(Character.toLowerCase(name.charAt(0)) + name.substring(1), fn);
    }

    private static ILuaValue getSlot(ILuaEngine engine, IInteractableBlock block, ILuaValue... args) {
        int off = LuaBinder.getOffset(args);
        if (!InteractionBindingSupport.hasMinArgs(args, off, 1)) {
            return engine.nilValue();
        }
        int slot = args[off].asInt();
        IInteractableItem item = Platform.getInteraction().getInteractableItem(block, slot);
        return item != null ? InteractionLuaBinding.wrapItem(engine, item) : engine.nilValue();
    }

    private static ILuaValue getSlots(ILuaEngine engine, IInteractableBlock block, ILuaValue... args) {
        int off = LuaBinder.getOffset(args);
        String side = InteractionBindingSupport.hasMinArgs(args, off, 1) && args[off].isString()
                ? args[off].asString() : null;
        List<Map<String, Object>> slots = block.getItemSlots(side);
        return slots != null ? InteractionLuaBinding.wrapValue(engine, slots) : engine.nilValue();
    }

    private static ILuaValue extractItem(ILuaEngine engine, IInteractableBlock block, ILuaValue... args) {
        int off = LuaBinder.getOffset(args);
        if (!InteractionBindingSupport.hasMinArgs(args, off, 1)) {
            return engine.nilValue();
        }
        int slot = args[off].asInt();
        int count = InteractionBindingSupport.hasMinArgs(args, off, 2) ? args[off + 1].asInt() : 1;
        Map<String, Object> result = block.extractItem(slot, count, null);
        return result != null ? InteractionLuaBinding.wrapValue(engine, result) : engine.nilValue();
    }

    private static ILuaValue insertItem(ILuaEngine engine, IInteractableBlock block, ILuaValue... args) {
        int off = LuaBinder.getOffset(args);
        if (!InteractionBindingSupport.hasMinArgs(args, off, 2)) {
            return engine.wrapNumber(0);
        }
        int slot = -1;
        String itemId;
        int count;
        if (args[off].isNumber() && args[off + 1].isString()) {
            slot = args[off].asInt();
            itemId = args[off + 1].asString();
            count = InteractionBindingSupport.hasMinArgs(args, off, 3) ? args[off + 2].asInt() : 1;
        } else if (args[off].isString()) {
            itemId = args[off].asString();
            count = InteractionBindingSupport.hasMinArgs(args, off, 2) ? args[off + 1].asInt() : 1;
            if (InteractionBindingSupport.hasMinArgs(args, off, 3)) {
                slot = args[off + 2].asInt();
            }
        } else {
            return engine.wrapNumber(0);
        }
        if (count <= 0) {
            return engine.wrapNumber(0);
        }
        int inserted = insert(block, slot, itemId, count);
        return engine.wrapNumber(inserted);
    }

    private static int insert(IInteractableBlock block, int slot, String itemId, int count) {
        IPlatformTransfer transfer = Platform.getTransferCapabilityOrNull();
        if (transfer != null) {
            return transfer.insertItemAtSlot(block.getDimension(), block.getX(), block.getY(), block.getZ(),
                    slot, itemId, count, null, false);
        }
        return block.insertItem(itemId, count, null);
    }
}

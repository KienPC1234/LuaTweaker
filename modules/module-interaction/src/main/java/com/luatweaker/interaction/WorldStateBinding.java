package com.luatweaker.interaction;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

/** Binds block-state and block-entity data operations. */
final class WorldStateBinding {

    private WorldStateBinding() {
    }

    static void bindWorkspaceState(ILuaEngine engine, ILuaTable workspaceTable) {
        bindGetBlockState(engine, workspaceTable);
        bindSetBlockState(engine, workspaceTable);
        bindGetBlockEntityData(engine, workspaceTable);
        bindSetBlockEntityData(engine, workspaceTable);
        bindEjectContainerItem(engine, workspaceTable);
    }

    record DimensionCoords(String dimension, int off) {
    }

    /**
     * Reads an optional leading dimension string; kept for bulk operations whose
     * rectangular coordinate layout is read by their own parsers.
     */
    static DimensionCoords readDimensionCoords(ILuaValue... args) {
        int off = LuaBinder.getOffset(args);
        int dimOff = -1;
        if (InteractionBindingSupport.hasMinArgs(args, off, 1)
                && args[off].toJavaObject() instanceof String) {
            dimOff = off;
            off = off + 1;
        }
        String dimension =
                dimOff >= 0 ? args[dimOff].asString() : InteractionBindingSupport.DEFAULT_DIMENSION;
        return new DimensionCoords(dimension, off);
    }

    // ===== BlockState API (GetBlockState([dim,] x, y, z | pos)) =====
    private static void bindGetBlockState(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("GetBlockState", args -> {
            InteractionBindingSupport.CoordinateArgs coords =
                    InteractionParse.readCoordinates(args, "World:GetBlockState");
            if (coords == null) {
                return engine.nilValue();
            }
            java.util.Map<String, Object> state = com.luatweaker.api.pal.Platform.getInteraction()
                    .getBlockState(coords.dimension(), coords.x(), coords.y(), coords.z());
            return state != null ? InteractionLuaBinding.wrapValue(engine, state) : engine.nilValue();
        });
        workspaceTable.rawset("getBlockState", workspaceTable.rawget("GetBlockState"));
    }

    private static void bindSetBlockState(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("SetBlockState", args -> {
            InteractionBindingSupport.CoordinateArgs coords =
                    InteractionParse.readCoordinates(args, "World:SetBlockState");
            int off = coords == null ? -1 : coords.cursor();
            if (coords == null || off >= args.length || !args[off].isString()) {
                return engine.nilValue();
            }
            String blockId = args[off].asString();
            java.util.Map<String, Object> properties = null;
            if (off + 1 < args.length && args[off + 1].isTable()) {
                properties = InteractionLuaBinding.toJavaMap(args[off + 1].asTable());
            }
            return engine.wrapBoolean(com.luatweaker.api.pal.Platform.getInteraction()
                    .setBlockState(coords.dimension(), coords.x(), coords.y(), coords.z(), blockId, properties));
        });
        workspaceTable.rawset("setBlockState", workspaceTable.rawget("SetBlockState"));
    }

    // ===== BlockEntity NBT API (GetBlockEntityData([dim,] x, y, z | pos)) =====
    private static void bindGetBlockEntityData(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("GetBlockEntityData", args -> {
            InteractionBindingSupport.CoordinateArgs coords =
                    InteractionParse.readCoordinates(args, "World:GetBlockEntityData");
            if (coords == null) {
                return engine.nilValue();
            }
            java.util.Map<String, Object> data = com.luatweaker.api.pal.Platform.getInteraction()
                    .getBlockEntityData(coords.dimension(), coords.x(), coords.y(), coords.z());
            return data != null ? InteractionLuaBinding.wrapValue(engine, data) : engine.nilValue();
        });
        workspaceTable.rawset("getBlockEntityData", workspaceTable.rawget("GetBlockEntityData"));
    }

    private static void bindSetBlockEntityData(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("SetBlockEntityData", args -> {
            InteractionBindingSupport.CoordinateArgs coords =
                    InteractionParse.readCoordinates(args, "World:SetBlockEntityData");
            int off = coords == null ? -1 : coords.cursor();
            if (coords == null || off >= args.length || !args[off].isTable()) {
                return engine.wrapBoolean(false);
            }
            java.util.Map<String, Object> data = InteractionLuaBinding.toJavaMap(args[off].asTable());
            return engine.wrapBoolean(com.luatweaker.api.pal.Platform.getInteraction()
                    .setBlockEntityData(coords.dimension(), coords.x(), coords.y(), coords.z(), data));
        });
        workspaceTable.rawset("setBlockEntityData", workspaceTable.rawget("SetBlockEntityData"));
    }

    // ===== Container ejection (EjectContainerItem([dim,] x, y, z | pos, slot [, count])) =====
    private static void bindEjectContainerItem(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("EjectContainerItem", args -> {
            InteractionBindingSupport.CoordinateArgs coords =
                    InteractionParse.readCoordinates(args, "World:EjectContainerItem");
            int off = coords == null ? -1 : coords.cursor();
            if (coords == null || !InteractionBindingSupport.hasMinArgs(args, off, 1)) {
                return engine.wrapBoolean(false);
            }
            int slot = args[off].asInt();
            int count = InteractionBindingSupport.hasMinArgs(args, off, 2) ? args[off + 1].asInt() : 1;
            return engine.wrapBoolean(com.luatweaker.api.pal.Platform.getInteraction()
                    .ejectContainerItem(coords.dimension(), coords.x(), coords.y(), coords.z(), slot, count));
        });
        workspaceTable.rawset("ejectContainerItem", workspaceTable.rawget("EjectContainerItem"));
    }
}

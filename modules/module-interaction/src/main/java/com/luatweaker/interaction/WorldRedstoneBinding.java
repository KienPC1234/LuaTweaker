package com.luatweaker.interaction;

import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;

/**
 * Binds advanced low-level redstone primitives on the Lua {@code World} table:
 * {@code UpdateComparatorOutput}, {@code GetDirectSignal},
 * {@code HasNeighborSignal}, and {@code GetAnalogOutputSignal}.
 */
final class WorldRedstoneBinding {

    private WorldRedstoneBinding() {
    }

    static void bind(ILuaEngine engine, ILuaTable workspaceTable) {
        bindUpdateComparatorOutput(engine, workspaceTable);
        bindGetDirectSignal(engine, workspaceTable);
        bindHasNeighborSignal(engine, workspaceTable);
        bindGetAnalogOutputSignal(engine, workspaceTable);
    }

    private static void bindUpdateComparatorOutput(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("UpdateComparatorOutput", args -> {
            InteractionBindingSupport.CoordinateArgs pos =
                    InteractionParse.readCoordinates(args, "World:UpdateComparatorOutput");
            if (pos == null) {
                return engine.wrapBoolean(false);
            }
            return engine.wrapBoolean(Platform.getInteraction()
                    .updateComparatorOutput(pos.dimension(), pos.x(), pos.y(), pos.z()));
        });
        workspaceTable.rawset("updateComparatorOutput", workspaceTable.rawget("UpdateComparatorOutput"));
    }

    private static void bindGetDirectSignal(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("GetDirectSignal", args -> {
            InteractionBindingSupport.CoordinateArgs pos =
                    InteractionParse.readCoordinates(args, "World:GetDirectSignal");
            if (pos == null) {
                return engine.wrapNumber(0);
            }
            String dir = pos.cursor() < args.length && !args[pos.cursor()].isNil()
                    ? args[pos.cursor()].asString() : null;
            return engine.wrapNumber(Platform.getInteraction()
                    .getDirectSignal(pos.dimension(), pos.x(), pos.y(), pos.z(), dir));
        });
        workspaceTable.rawset("getDirectSignal", workspaceTable.rawget("GetDirectSignal"));
    }

    private static void bindHasNeighborSignal(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("HasNeighborSignal", args -> {
            InteractionBindingSupport.CoordinateArgs pos =
                    InteractionParse.readCoordinates(args, "World:HasNeighborSignal");
            if (pos == null) {
                return engine.wrapBoolean(false);
            }
            return engine.wrapBoolean(Platform.getInteraction()
                    .hasNeighborSignal(pos.dimension(), pos.x(), pos.y(), pos.z()));
        });
        workspaceTable.rawset("hasNeighborSignal", workspaceTable.rawget("HasNeighborSignal"));
    }

    private static void bindGetAnalogOutputSignal(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("GetAnalogOutputSignal", args -> {
            InteractionBindingSupport.CoordinateArgs pos =
                    InteractionParse.readCoordinates(args, "World:GetAnalogOutputSignal");
            if (pos == null) {
                return engine.wrapNumber(0);
            }
            return engine.wrapNumber(Platform.getInteraction()
                    .getAnalogOutputSignal(pos.dimension(), pos.x(), pos.y(), pos.z()));
        });
        workspaceTable.rawset("getAnalogOutputSignal", workspaceTable.rawget("GetAnalogOutputSignal"));
    }
}

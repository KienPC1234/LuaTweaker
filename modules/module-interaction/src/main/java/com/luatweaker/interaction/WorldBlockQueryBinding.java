package com.luatweaker.interaction;

import com.luatweaker.api.interaction.IInteractableBlock;
import com.luatweaker.api.interaction.IInteractionService;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

/** Binds the GetBlock workspace query. */
final class WorldBlockQueryBinding {

    private WorldBlockQueryBinding() {
    }

    static void bindGetBlock(ILuaEngine engine, ILuaTable workspaceTable, IInteractionService service) {
        workspaceTable.rawset("GetBlock", args -> {
            int off = LuaBinder.getOffset(args);
            int count = args.length - off;
            if (count <= 0) {
                return engine.nilValue();
            }
            BlockTarget target = readBlockTarget(args, off, count);
            if (target == null) {
                return engine.nilValue();
            }
            IInteractableBlock block = service.GetBlock(target.dimension(), target.x(), target.y(), target.z());
            return block != null ? InteractionLuaBinding.wrapBlock(engine, block) : engine.nilValue();
        });
        workspaceTable.rawset("getBlock", workspaceTable.rawget("GetBlock"));
    }

    private record BlockTarget(String dimension, int x, int y, int z) {
    }

    private static BlockTarget readBlockTarget(ILuaValue[] args, int off, int count) {
        if (args[off].isTable()) {
            return readTableTarget(args[off], null);
        }
        if (count >= 2 && args[off].toJavaObject() instanceof String && args[off + 1].isTable()) {
            return readTableTarget(args[off + 1], args[off].asString());
        }
        if (count >= 4 && args[off].isString()) {
            return new BlockTarget(args[off].asString(),
                    args[off + 1].asInt(), args[off + 2].asInt(), args[off + 3].asInt());
        }
        if (count >= 3 && args[off].isNumber()) {
            return new BlockTarget(InteractionBindingSupport.DEFAULT_DIMENSION,
                    args[off].asInt(), args[off + 1].asInt(), args[off + 2].asInt());
        }
        return null;
    }

    private static BlockTarget readTableTarget(ILuaValue value, String dimensionOverride) {
        if (!value.isTable()) {
            return null;
        }
        ILuaTable pos = value.asTable();
        int[] xyz = InteractionParse.tablePosition(pos);
        if (xyz.length == 0) {
            return null;
        }
        String dimension = dimensionOverride != null ? dimensionOverride : readTableDimension(pos);
        return new BlockTarget(dimension, xyz[0], xyz[1], xyz[2]);
    }

    static String readTableDimension(ILuaTable pos) {
        ILuaValue dimVal = pos.rawget(InteractionBindingSupport.KEY_DIMENSION);
        if (dimVal == null || dimVal.isNil()) {
            dimVal = pos.rawget(InteractionBindingSupport.KEY_DIMENSION_UPPER);
        }
        if (dimVal != null && !dimVal.isNil()) {
            return dimVal.asString();
        }
        return InteractionBindingSupport.DEFAULT_DIMENSION;
    }

}

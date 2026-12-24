package com.luatweaker.interaction;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;

/** Binds block-to-block energy/fluid/item transfers. */
final class WorldTransferBinding {

    private WorldTransferBinding() {
    }

    static void bindTransferCapabilities(ILuaEngine engine, ILuaTable workspaceTable) {
        bindEnergyTransfer(engine, workspaceTable);
        bindFluidTransfer(engine, workspaceTable);
        bindTransferItem(engine, workspaceTable);
    }

    private static void bindEnergyTransfer(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("TransferEnergy", args -> {
            int off = LuaBinder.getOffset(args);
            if (!InteractionBindingSupport.hasMinArgs(args, off, 3)) {
                return engine.wrapNumber(0);
            }
            InteractionVectors.TransferEndpoints endpoints =
                    InteractionVectors.readTransferEndpoints(args, off, 6);
            if (endpoints == null) {
                return engine.wrapNumber(0);
            }
            int cursor = endpoints.cursor();
            int amount = 0;
            Integer amountOpt = InteractionArgReaders.readIntArg(args, cursor, args.length);
            if (amountOpt != null) {
                amount = amountOpt;
                cursor++;
            }
            boolean sim = cursor < args.length && args[cursor].asBoolean();
            return engine.wrapNumber(com.luatweaker.api.pal.Platform.getInteraction().transferEnergy(
                    endpoints.dimension(),
                    endpoints.fromX(), endpoints.fromY(), endpoints.fromZ(),
                    endpoints.toX(), endpoints.toY(), endpoints.toZ(), amount, sim));
        });
        workspaceTable.rawset("transferEnergy", workspaceTable.rawget("TransferEnergy"));
    }

    private static void bindFluidTransfer(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("TransferFluid", args -> {
            int off = LuaBinder.getOffset(args);
            if (!InteractionBindingSupport.hasMinArgs(args, off, 3)) {
                return engine.wrapNumber(0);
            }
            InteractionVectors.TransferEndpoints endpoints =
                    InteractionVectors.readTransferEndpoints(args, off, 6);
            if (endpoints == null) {
                return engine.wrapNumber(0);
            }
            int cursor = endpoints.cursor();
            int amount = 0;
            Integer fluidAmount = InteractionArgReaders.readIntArg(args, cursor, args.length);
            if (fluidAmount != null) {
                amount = fluidAmount;
                cursor++;
            }
            boolean sim = cursor < args.length && args[cursor].asBoolean();
            return engine.wrapNumber(com.luatweaker.api.pal.Platform.getInteraction().transferFluid(
                    endpoints.dimension(),
                    endpoints.fromX(), endpoints.fromY(), endpoints.fromZ(),
                    endpoints.toX(), endpoints.toY(), endpoints.toZ(), amount, sim));
        });
        workspaceTable.rawset("transferFluid", workspaceTable.rawget("TransferFluid"));
    }

    private record ItemTransfer(String dimension, int fromX, int fromY, int fromZ, int fromSlot,
            int toX, int toY, int toZ, int toSlot, int cursor) {
    }

    private static void bindTransferItem(ILuaEngine engine, ILuaTable workspaceTable) {
        // TransferItem([dim,] fromPos, fromSlot, toPos, toSlot [, maxCount [, simulate]])
        // or TransferItem([dim,] fromPos, toPos, slotFrom, slotTo [, maxCount [, simulate]]).
        workspaceTable.rawset("TransferItem", args -> {
            int off = LuaBinder.getOffset(args);
            if (!InteractionBindingSupport.hasMinArgs(args, off, 2)) {
                return engine.wrapNumber(0);
            }
            ItemTransfer transfer = readItemTransfer(args, off);
            if (transfer == null) {
                return engine.wrapNumber(0);
            }
            int cursor = transfer.cursor();
            int maxCount = 64;
            Integer countOpt = InteractionArgReaders.readIntArg(args, cursor, args.length);
            if (countOpt != null) {
                maxCount = countOpt;
                cursor++;
            }
            boolean sim = cursor < args.length && args[cursor].asBoolean();
            return engine.wrapNumber(com.luatweaker.api.pal.Platform.getInteraction().transferItem(
                    transfer.dimension(),
                    transfer.fromX(), transfer.fromY(), transfer.fromZ(), transfer.fromSlot(),
                    transfer.toX(), transfer.toY(), transfer.toZ(), transfer.toSlot(), maxCount, sim));
        });
        workspaceTable.rawset("transferItem", workspaceTable.rawget("TransferItem"));
    }

    private static ItemTransfer readItemTransfer(ILuaValue[] args, int off) {
        String dimension = InteractionBindingSupport.DEFAULT_DIMENSION;
        int cursor = off;
        if (cursor < args.length && args[cursor].toJavaObject() instanceof String) {
            dimension = args[cursor].asString();
            cursor++;
        }
        if (cursor >= args.length) {
            return null;
        }
        if (args[cursor].isTable()) {
            return readItemTransferTable(args, cursor, dimension);
        }
        return readItemTransferNumbers(args, cursor, dimension);
    }

    private static ItemTransfer readItemTransferTable(ILuaValue[] args, int start, String dimension) {
        int[] from = InteractionParse.tablePosition(args[start].asTable());
        int cursor = start + 1;
        if (from.length == 0 || cursor >= args.length) {
            return null;
        }
        return args[cursor].isTable()
                ? readDocumentedItemOrder(args, cursor, dimension, from)
                : readLegacyItemOrder(args, cursor, dimension, from);
    }

    private static ItemTransfer readDocumentedItemOrder(ILuaValue[] args, int start, String dimension, int... from) {
        int[] to = InteractionParse.tablePosition(args[start].asTable());
        int cursor = start + 1;
        if (to.length == 0 || !InteractionBindingSupport.hasMinArgs(args, cursor, 2)) {
            return null;
        }
        int fromSlot = args[cursor++].asInt();
        int toSlot = args[cursor++].asInt();
        return new ItemTransfer(dimension, from[0], from[1], from[2], fromSlot,
                to[0], to[1], to[2], toSlot, cursor);
    }

    private static ItemTransfer readLegacyItemOrder(ILuaValue[] args, int start, String dimension, int... from) {
        int cursor = start;
        int fromSlot = args[cursor++].asInt();
        if (cursor >= args.length || !args[cursor].isTable()) {
            return null;
        }
        int[] to = InteractionParse.tablePosition(args[cursor].asTable());
        if (to.length == 0) {
            return null;
        }
        cursor++;
        int toSlot = cursor < args.length && args[cursor].isNumber() ? args[cursor].asInt() : -1;
        if (cursor < args.length && args[cursor].isNumber()) {
            cursor++;
        }
        return new ItemTransfer(dimension, from[0], from[1], from[2], fromSlot,
                to[0], to[1], to[2], toSlot, cursor);
    }

    private static ItemTransfer readItemTransferNumbers(ILuaValue[] args, int start, String dimension) {
        if (!InteractionBindingSupport.hasMinArgs(args, start, 9)) {
            return null;
        }
        int cursor = start;
        int fromX = args[cursor++].asInt();
        int fromY = args[cursor++].asInt();
        int fromZ = args[cursor++].asInt();
        int fromSlot = args[cursor++].asInt();
        int toX = args[cursor++].asInt();
        int toY = args[cursor++].asInt();
        int toZ = args[cursor++].asInt();
        int toSlot = args[cursor++].asInt();
        return new ItemTransfer(dimension, fromX, fromY, fromZ, fromSlot,
                toX, toY, toZ, toSlot, cursor);
    }
}

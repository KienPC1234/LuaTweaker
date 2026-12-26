package com.luatweaker.interaction;

import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.core.bind.LuaBinder;
import com.luatweaker.interaction.DoubleCoordsReader.DoubleCoords;

/** Binds low-level world and redstone primitive operations on the Lua World table. */
final class WorldPrimitivesBinding {

    private WorldPrimitivesBinding() {
    }

    static void bind(ILuaEngine engine, ILuaTable workspaceTable) {
        bindUpdateNeighbors(engine, workspaceTable);
        bindSetChunkForced(engine, workspaceTable);
        bindScheduleBlockTick(engine, workspaceTable);
        bindCreateExplosion(engine, workspaceTable);
        bindStrikeLightning(engine, workspaceTable);
        bindSpawnItem(engine, workspaceTable);
    }

    private static void bindUpdateNeighbors(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("UpdateNeighbors", args -> {
            InteractionBindingSupport.CoordinateArgs pos =
                    InteractionParse.readCoordinates(args, "World:UpdateNeighbors");
            if (pos == null) {
                return engine.wrapBoolean(false);
            }
            return engine.wrapBoolean(Platform.getInteraction()
                    .updateNeighbors(pos.dimension(), pos.x(), pos.y(), pos.z()));
        });
        workspaceTable.rawset("updateNeighbors", workspaceTable.rawget("UpdateNeighbors"));
    }

    private static void bindSetChunkForced(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("SetChunkForced", args -> {
            int off = LuaBinder.getOffset(args);
            String dim = InteractionBindingSupport.DEFAULT_DIMENSION;
            if (InteractionBindingSupport.hasMinArgs(args, off, 2)
                    && args[off].toJavaObject() instanceof String
                    && args[off + 1].isNumber()) {
                dim = args[off++].asString();
            }
            if (!InteractionBindingSupport.hasMinArgs(args, off, 3)
                    || !args[off].isNumber() || !args[off + 1].isNumber()) {
                InteractionBindingSupport.warn(
                        "World:SetChunkForced requires ([dimension,] chunkX, chunkZ, forced)");
                return engine.wrapBoolean(false);
            }
            int chunkX = args[off].asInt();
            int chunkZ = args[off + 1].asInt();
            boolean forced = args[off + 2].asBoolean();
            return engine.wrapBoolean(Platform.getInteraction()
                    .setChunkForced(dim, chunkX, chunkZ, forced));
        });
        workspaceTable.rawset("setChunkForced", workspaceTable.rawget("SetChunkForced"));
    }

    private static void bindScheduleBlockTick(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("ScheduleBlockTick", args -> {
            InteractionBindingSupport.CoordinateArgs pos =
                    InteractionParse.readCoordinates(args, "World:ScheduleBlockTick");
            if (pos == null || pos.cursor() >= args.length || !args[pos.cursor()].isNumber()) {
                return engine.wrapBoolean(false);
            }
            int delayTicks = args[pos.cursor()].asInt();
            return engine.wrapBoolean(Platform.getInteraction()
                    .scheduleBlockTick(pos.dimension(), pos.x(), pos.y(), pos.z(), delayTicks));
        });
        workspaceTable.rawset("scheduleBlockTick", workspaceTable.rawget("ScheduleBlockTick"));
    }

    private static void bindCreateExplosion(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("CreateExplosion", args -> {
            DoubleCoords pos = DoubleCoordsReader.read(args, "World:CreateExplosion");
            if (pos == null || pos.cursor() >= args.length || !args[pos.cursor()].isNumber()) {
                return engine.wrapBoolean(false);
            }
            float power = (float) args[pos.cursor()].asDouble();
            boolean causesFire = pos.cursor() + 1 < args.length && args[pos.cursor() + 1].asBoolean();
            boolean breakBlocks = pos.cursor() + 2 >= args.length || args[pos.cursor() + 2].asBoolean();
            return engine.wrapBoolean(Platform.getInteraction()
                    .createExplosion(pos.dimension(), pos.x(), pos.y(), pos.z(), power, causesFire, breakBlocks));
        });
        workspaceTable.rawset("createExplosion", workspaceTable.rawget("CreateExplosion"));
    }

    private static void bindStrikeLightning(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("StrikeLightning", args -> {
            DoubleCoords pos = DoubleCoordsReader.read(args, "World:StrikeLightning");
            if (pos == null) {
                return engine.wrapBoolean(false);
            }
            boolean visualOnly = pos.cursor() < args.length && args[pos.cursor()].asBoolean();
            return engine.wrapBoolean(Platform.getInteraction()
                    .strikeLightning(pos.dimension(), pos.x(), pos.y(), pos.z(), visualOnly));
        });
        workspaceTable.rawset("strikeLightning", workspaceTable.rawget("StrikeLightning"));
    }

    private static void bindSpawnItem(ILuaEngine engine, ILuaTable workspaceTable) {
        workspaceTable.rawset("SpawnItem", args -> {
            DoubleCoords pos = DoubleCoordsReader.read(args, "World:SpawnItem");
            if (pos == null || pos.cursor() >= args.length || args[pos.cursor()].isNil()) {
                return engine.wrapBoolean(false);
            }
            int c = pos.cursor();
            String itemId = args[c].asString();
            int count = (int) DoubleCoordsReader.optDouble(args, c + 1, 1.0);
            double vx = DoubleCoordsReader.optDouble(args, c + 2, 0.0);
            double vy = DoubleCoordsReader.optDouble(args, c + 3, 0.0);
            double vz = DoubleCoordsReader.optDouble(args, c + 4, 0.0);
            return engine.wrapBoolean(Platform.getInteraction()
                    .spawnItem(pos.dimension(), pos.x(), pos.y(), pos.z(), itemId, count, vx, vy, vz));
        });
        workspaceTable.rawset("spawnItem", workspaceTable.rawget("SpawnItem"));
    }
}

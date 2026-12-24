package com.luatweaker.common.command.core;

import com.luatweaker.api.command.ICommandSender;
import com.luatweaker.common.command.MinecraftCommandSender;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.dimension.DimensionServiceImpl;
import com.luatweaker.spawn.SpawnRuleServiceImpl;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Shared live-service and sender lookups for the built-in {@code /lt} commands. */
final class CoreCommandContext {

    private CoreCommandContext() {
    }

    static @Nullable DimensionServiceImpl dimensionService() {
        Object service = LuaServiceRegistry.get("DimensionServiceImpl");
        return service instanceof DimensionServiceImpl dimension ? dimension : null;
    }

    static @Nullable SpawnRuleServiceImpl spawnService() {
        Object service = LuaServiceRegistry.get("SpawnRuleServiceImpl");
        return service instanceof SpawnRuleServiceImpl spawn ? spawn : null;
    }

    static @Nullable ServerPlayer playerOf(@Nullable ICommandSender sender) {
        if (!(sender instanceof MinecraftCommandSender commandSender)) {
            return null;
        }
        CommandSourceStack source = commandSender.getSource();
        return source.getEntity() instanceof ServerPlayer player ? player : null;
    }
}

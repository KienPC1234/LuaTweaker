package com.luatweaker.common.container;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.common.util.CallbackFirewall;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Dispatches optional Lua lifecycle and redstone output callbacks for {@link CustomContainerBlock}.
 */
final class MachineLifecycleHooks {

    private static final int MIN_REDSTONE_SIGNAL = 0;
    private static final int MAX_REDSTONE_SIGNAL = 15;

    private MachineLifecycleHooks() {
    }

    static void fireOnPlace(Block block, Level level, BlockPos pos) {
        BiConsumer<Object, Object> handler = CustomContainerRegistry.ON_PLACE_HANDLERS.get(block);
        if (handler == null) {
            return;
        }
        Map<String, Object> posMap = posMap(pos);
        CallbackFirewall.run(() -> handler.accept(posMap, null),
                LogStage.SYSTEM, () -> "Failed Lua onPlace handler at " + pos);
    }

    static void fireOnRemove(Block block, BlockPos pos, boolean isMoving) {
        BiConsumer<Object, Object> handler = CustomContainerRegistry.ON_REMOVE_HANDLERS.get(block);
        if (handler == null) {
            return;
        }
        Map<String, Object> posMap = posMap(pos);
        CallbackFirewall.run(() -> handler.accept(posMap, isMoving),
                LogStage.SYSTEM, () -> "Failed Lua onRemove handler at " + pos);
    }

    static boolean isSignalSource(Block block) {
        return CustomContainerRegistry.SIGNAL_SOURCES.contains(block)
                || CustomContainerRegistry.SIGNAL_HANDLERS.containsKey(block)
                || CustomContainerRegistry.DIRECT_SIGNAL_HANDLERS.containsKey(block);
    }

    static int getSignal(Block block, BlockGetter level, BlockPos pos, Direction direction) {
        return dispatchSignal(CustomContainerRegistry.SIGNAL_HANDLERS.get(block), pos, direction, "onGetSignal");
    }

    static int getDirectSignal(Block block, BlockGetter level, BlockPos pos, Direction direction) {
        return dispatchSignal(CustomContainerRegistry.DIRECT_SIGNAL_HANDLERS.get(block), pos, direction, "onGetDirectSignal");
    }

    private static int dispatchSignal(BiFunction<Object, Object, Integer> handler,
                                      BlockPos pos, Direction direction, String hookName) {
        if (handler == null) {
            return MIN_REDSTONE_SIGNAL;
        }
        Map<String, Object> posMap = posMap(pos);
        String dirName = direction.getOpposite().getName();
        Integer raw = CallbackFirewall.supply(() -> handler.apply(posMap, dirName),
                MIN_REDSTONE_SIGNAL, LogStage.SYSTEM,
                () -> "Failed Lua " + hookName + " handler at " + pos);
        return clampSignal(raw);
    }

    static boolean hasAnalogOutputSignal(Block block) {
        return CustomContainerRegistry.COMPARATOR_HANDLERS.containsKey(block);
    }

    static int getAnalogOutputSignal(Block block, Level level, BlockPos pos) {
        Function<Object, Integer> handler = CustomContainerRegistry.COMPARATOR_HANDLERS.get(block);
        if (handler == null) {
            return MIN_REDSTONE_SIGNAL;
        }
        Map<String, Object> data = level.getBlockEntity(pos) instanceof CustomContainerBlockEntity be
                ? be.machineSnapshot(pos)
                : posMap(pos);
        Integer raw = CallbackFirewall.supply(() -> handler.apply(data),
                MIN_REDSTONE_SIGNAL, LogStage.SYSTEM,
                () -> "Failed Lua comparatorOutput handler at " + pos);
        return clampSignal(raw);
    }

    private static int clampSignal(Integer value) {
        if (value == null) {
            return MIN_REDSTONE_SIGNAL;
        }
        return Math.max(MIN_REDSTONE_SIGNAL, Math.min(MAX_REDSTONE_SIGNAL, value));
    }

    private static Map<String, Object> posMap(BlockPos pos) {
        return Map.of("X", pos.getX(), "Y", pos.getY(), "Z", pos.getZ());
    }
}

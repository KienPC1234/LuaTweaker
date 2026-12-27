package com.luatweaker.common.container;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.util.CallbackFirewall;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * Runtime spec validation, item filtering, reload rebinding, and ticker lookup
 * for {@link CustomContainerBlock}.
 */
final class ContainerBlockBehavior {

    static final ContainerSpec EMPTY_SPEC = new ContainerSpec(
            1, 1, "none", null, 8.0, Map.of(), Set.of(), null,
            0, 0, 0, 0, List.of(), null, false, null, false, null,
            List.of(), null, null, null, false);

    private ContainerBlockBehavior() {
    }

    static boolean acceptsItem(@Nullable BiFunction<Object, Object, Boolean> filter,
                               ItemStack stack, String blockId) {
        if (filter == null || stack == null || stack.isEmpty()) {
            return true;
        }
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return Boolean.TRUE.equals(CallbackFirewall.supply(
                () -> filter.apply(itemId, stack.getCount()), Boolean.FALSE, LogStage.SYSTEM,
                () -> "Container itemFilter failed for " + blockId));
    }

    static ContainerSpec warnAndAdopt(String blockId, ContainerSpec previous, ContainerSpec refreshed) {
        if (previous.hasFrozenDifference(refreshed)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Block '" + blockId + "' changed geometry/blockstate/shape on reload;"
                            + " that requires a game restart and was not applied"
                            + " (live behaviour was refreshed)");
        }
        if (previous.renderHandler() == null && refreshed.renderHandler() != null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Block '" + blockId + "' added :OnRender on reload; the block entity renderer"
                            + " is registered at load, so restart the game to see it");
        }
        return ContainerSpec.adoptRuntime(previous, refreshed);
    }

    @Nullable
    static <T extends BlockEntity> BlockEntityTicker<T> tickerFor(
            CustomContainerBlock block, ContainerSpec current, Level level, BlockEntityType<T> type) {
        if (level.isClientSide() || current.tickHandler() == null) {
            return null;
        }
        BlockEntityType<?> ownType = CustomContainerRegistry.TYPE_BY_BLOCK.get(block);
        if (ownType == null || !Objects.equals(ownType, type)) {
            return null;
        }
        return (tickLevel, tickPos, tickState, blockEntity) -> CustomContainerBlockEntity.machineTick(
                tickLevel, tickPos, tickState, (CustomContainerBlockEntity) blockEntity);
    }
}

package com.luatweaker.common.platform;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import dev.architectury.hooks.item.tool.AxeItemHooks;
import dev.architectury.hooks.item.tool.HoeItemHooks;
import dev.architectury.hooks.item.tool.ShovelItemHooks;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tool block-transformation helpers for {@link ArchitecturyServiceImpl}.
 */
final class ArchitecturyRegistryOps {

    private static final String PREFIX = "[Architectury] ";
    private static final String KIND_STRIP = "strip";
    private static final String KIND_FLATTEN = "flatten";
    private static final String KIND_TILL = "till";
    private static final Map<String, String> TOOL_KINDS = Map.of(
            KIND_STRIP, KIND_STRIP,
            "axe", KIND_STRIP,
            KIND_FLATTEN, KIND_FLATTEN,
            "shovel", KIND_FLATTEN,
            KIND_TILL, KIND_TILL,
            "hoe", KIND_TILL
    );

    private static final Set<String> REGISTERED_TRANSFORMS = ConcurrentHashMap.newKeySet();

    private ArchitecturyRegistryOps() {
    }

    static boolean addToolTransform(@Nullable String toolKind, @Nullable String inputId, @Nullable String resultId) {
        String canonical = toolKind == null ? null : TOOL_KINDS.get(toolKind.trim().toLowerCase(Locale.ROOT));
        Block input = ArchitecturyPlatformOps.resolveBlock(inputId);
        Block result = ArchitecturyPlatformOps.resolveBlock(resultId);
        if (canonical == null || input == null || result == null) {
            return false;
        }
        String key = canonical + "|" + inputId.trim() + "|" + resultId.trim();
        return switch (canonical) {
            case KIND_STRIP -> registerStrippable(input, result, key);
            case KIND_FLATTEN -> registerFlattenable(input, result, key);
            case KIND_TILL -> registerTillable(input, result, key);
            default -> false;
        };
    }

    private static boolean registerStrippable(Block input, Block result, String key) {
        if (!input.defaultBlockState().hasProperty(BlockStateProperties.AXIS)
                || !result.defaultBlockState().hasProperty(BlockStateProperties.AXIS)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    PREFIX + "addToolTransform('strip') requires both blocks to have AXIS property");
            return false;
        }
        if (REGISTERED_TRANSFORMS.add(key)) {
            AxeItemHooks.addStrippable(input, result);
        }
        return true;
    }

    private static boolean registerFlattenable(Block input, Block result, String key) {
        if (REGISTERED_TRANSFORMS.add(key)) {
            ShovelItemHooks.addFlattenable(input, result.defaultBlockState());
        }
        return true;
    }

    private static boolean registerTillable(Block input, Block result, String key) {
        if (REGISTERED_TRANSFORMS.add(key)) {
            HoeItemHooks.addTillable(input, HoeItem::onlyIfAirAbove, ctx -> {
            }, ctx -> result.defaultBlockState());
        }
        return true;
    }

}

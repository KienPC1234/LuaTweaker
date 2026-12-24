package com.luatweaker.common.content.registrar;

import com.luatweaker.api.content.IBlockBuilder;
import com.luatweaker.api.content.IContentService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Tracks shape-hooked blocks and re-points them at the reloaded engine's builder.
 * Kept separate from {@link BlockShapeFactory} so the reflection-free rebind map
 * lives in one small collaborator.
 */
public final class BlockShapeRebinder {

    private static final Map<Block, ShapeRebind> SHAPE_BUILDERS = new ConcurrentHashMap<>();

    private BlockShapeRebinder() {
    }

    private record ShapeRebind(String id, AtomicReference<IBlockBuilder> builderRef) {
    }

    static void register(Block block, String id, AtomicReference<IBlockBuilder> builderRef) {
        SHAPE_BUILDERS.put(block, new ShapeRebind(id, builderRef));
    }

    /** Re-points every shape-hooked block at the reloaded engine's builder (same id). */
    public static int rebindAll(IContentService contentService,
                                Function<String, ResourceLocation> idParser) {
        if (contentService == null || idParser == null) {
            return 0;
        }
        Map<ResourceLocation, IBlockBuilder> fresh = new ConcurrentHashMap<>();
        for (IBlockBuilder builder : contentService.getRegisteredBlocks()) {
            fresh.put(idParser.apply(builder.getId()), builder);
        }
        int rebound = 0;
        for (ShapeRebind rebind : SHAPE_BUILDERS.values()) {
            IBlockBuilder next = fresh.get(idParser.apply(rebind.id()));
            if (next != null) {
                rebind.builderRef().set(next);
                rebound++;
            }
        }
        return rebound;
    }
}

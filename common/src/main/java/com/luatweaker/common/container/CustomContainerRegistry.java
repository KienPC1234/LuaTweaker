package com.luatweaker.common.container;

import com.luatweaker.api.content.MachineBarSpec;
import com.luatweaker.api.content.MachineButtonSpec;
import com.luatweaker.api.content.MachineLabelSpec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Registry of Lua-configured container menu types and block entity types, keyed by block. */
public final class CustomContainerRegistry {

    public static final Map<ResourceLocation, MenuType<CustomContainerMenu>> CONTAINER_MENUS = new ConcurrentHashMap<>();
    public static final Map<CustomContainerBlock, BlockEntityType<CustomContainerBlockEntity>> TYPE_BY_BLOCK = new ConcurrentHashMap<>();
    public static final Map<ResourceLocation, BlockEntityType<CustomContainerBlockEntity>> CONTAINER_BE_TYPES = new ConcurrentHashMap<>();
    /** Custom GUI background texture per menu type (null = default container panel). */
    public static final Map<MenuType<CustomContainerMenu>, String> CONTAINER_TEXTURES = new ConcurrentHashMap<>();
    /** Custom slot cell texture per menu type (null = default slot.png). */
    public static final Map<MenuType<CustomContainerMenu>, String> CONTAINER_SLOT_TEXTURES = new ConcurrentHashMap<>();
    /** GUI bar elements per menu type (energy/fluid/progress), rendered on top of the panel. */
    public static final Map<MenuType<CustomContainerMenu>, List<MachineBarSpec>> CONTAINER_BARS = new ConcurrentHashMap<>();
    /** Interactive buttons per menu type. */
    public static final Map<MenuType<CustomContainerMenu>, List<MachineButtonSpec>> CONTAINER_BUTTONS = new ConcurrentHashMap<>();
    /** Text labels per menu type. */
    public static final Map<MenuType<CustomContainerMenu>, List<MachineLabelSpec>> CONTAINER_LABELS = new ConcurrentHashMap<>();
    /** Server-side button click callbacks per block. */
    public static final Map<Block, BiConsumer<Object, String>> BUTTON_HANDLERS = new ConcurrentHashMap<>();
    /** Neighbor change callbacks per block. */
    public static final Map<Block, BiConsumer<Object, Object>> NEIGHBOR_HANDLERS = new ConcurrentHashMap<>();
    /** Block placement callbacks per block. */
    public static final Map<Block, BiConsumer<Object, Object>> ON_PLACE_HANDLERS = new ConcurrentHashMap<>();
    /** Block removal callbacks per block. */
    public static final Map<Block, BiConsumer<Object, Object>> ON_REMOVE_HANDLERS = new ConcurrentHashMap<>();
    /** Tick interval override (in game ticks) per block; default 1. */
    public static final Map<Block, Integer> TICK_INTERVALS = new ConcurrentHashMap<>();
    /** Blocks that emit redstone signals. */
    public static final Set<Block> SIGNAL_SOURCES = ConcurrentHashMap.newKeySet();
    /** Weak redstone output callbacks per block. */
    public static final Map<Block, BiFunction<Object, Object, Integer>> SIGNAL_HANDLERS = new ConcurrentHashMap<>();
    /** Strong (direct) redstone output callbacks per block. */
    public static final Map<Block, BiFunction<Object, Object, Integer>> DIRECT_SIGNAL_HANDLERS = new ConcurrentHashMap<>();
    /** Comparator analog output (0..15) callbacks per block. */
    public static final Map<Block, Function<Object, Integer>> COMPARATOR_HANDLERS = new ConcurrentHashMap<>();
    /** Every block created from a Lua builder, keyed by registry id (reload rebinding). */
    public static final Map<ResourceLocation, Block> CREATED_BLOCKS = new ConcurrentHashMap<>();
    /** Container blocks by registry id, used to rebind runtime behaviour after a reload. */
    public static final Map<ResourceLocation, CustomContainerBlock> BLOCKS = new ConcurrentHashMap<>();
    /** Container blocks by their block entity type (client BER resolves the live handler). */
    public static final Map<BlockEntityType<?>, CustomContainerBlock> BLOCK_BY_TYPE = new ConcurrentHashMap<>();
    /** Experience drops per block when broken: [min, max]. */
    public static final Map<Block, int[]> EXP_DROPS = new ConcurrentHashMap<>();

    private CustomContainerRegistry() {}
}

package com.luatweaker.common.container;

import com.luatweaker.api.event.EventNames;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.common.integration.geckolib.GeoControllerSupport;
import com.luatweaker.common.util.CallbackFirewall;
import com.luatweaker.integration.geo.GeoModelSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Generic Lua-configured container block entity. The slot count is fixed by the
 * owning {@link CustomContainerBlock} (rows x cols from the Lua builder), so the
 * same block entity class serves any container size. Contents persist in NBT like a
 * vanilla chest ({@code Items} via {@link ContainerHelper}); any extra Lua NBT
 * fields are preserved through {@link #getExtraNbt()} / {@link #setExtraNbt()}.
 *
 * <p>Also implements {@link IItemHandler}, {@link IEnergyStorage} and
 * {@link IFluidHandler} (registered as the block capabilities), so external mods —
 * item pipes, energy cables, fluid ducts, scanner tools — read and move resources
 * through the standard NeoForge APIs. The Lua {@code itemFilter} rule applies to
 * pipe inserts as well. Energy/fluid/progress values are plain NBT keys
 * ({@code Energy}, {@code FluidId}, {@code FluidAmount}, {@code Progress}), so Lua
 * reads and writes them with the existing {@code World:GetBlockEntityData} /
 * {@code World:SetBlockEntityData} calls.</p>
 */
public class CustomContainerBlockEntity extends BlockEntity implements Container, WorldlyContainer, MenuProvider, GeoBlockEntity {
    private static final float MIN_PROGRESS = 0.0f;
    private static final float MAX_PROGRESS = 1.0f;


    private final AnimatableInstanceCache geoCache =
            GeckoLibUtil.createInstanceCache(this);
    private final CustomContainerBlock containerBlock;
    private final ContainerSpec spec;
    private final String defaultAnimation;

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public void registerControllers(ControllerRegistrar controllers) {
        ContainerSpec liveSpec = resolveSpec();
        GeoModelSpec geoSpec = liveSpec == null ? null : liveSpec.geoModel();
        if (geoSpec == null) {
            GeoControllerSupport.registerDefaultController(
                    controllers, this, this.defaultAnimation);
            return;
        }
        GeoControllerSupport.registerControllers(
                controllers, this, geoSpec,
                () -> {
                    ContainerSpec current = resolveSpec();
                    return current == null ? null : current.geoKeyframeHandler();
                });
    }

    private static final String TAG_EXTRA = "LuaData";
    private static final String TAG_ENERGY = "Energy";
    private static final String TAG_FLUID_ID = "FluidId";
    private static final String TAG_FLUID_AMOUNT = "FluidAmount";
    private static final String TAG_PROGRESS = "Progress";

    /** Fallback size when the owning block could not be resolved (rare). */
    private static final int DEFAULT_SLOT_COUNT = 24;
    /** Fallback menu geometry when the owning block could not be resolved. */
    private static final int DEFAULT_ROWS = 4;
    private static final int DEFAULT_COLS = 6;
    /** Fallback use reach (blocks) when the owning block could not be resolved. */
    private static final double DEFAULT_USE_DISTANCE = 8.0;
    /** Block-center offset for the use-distance check (half a block, vanilla convention). */
    private static final double BLOCK_CENTER_OFFSET = 0.5;

    /**
     * Backed by {@link NonNullList} (see the constructor); declared as {@link List} so callers
     * couple to the interface, and cast at the four {@link ContainerHelper} call sites.
     */
    private final List<ItemStack> items;
    private CompoundTag extraNbt = new CompoundTag();

    // ===== Machine state (Lua-driven via World:SetBlockEntityData / GetBlockEntityData) =====
    private int energyStored;
    private String fluidId = "";
    private int fluidAmount;
    private float progress;

    public CustomContainerBlockEntity(BlockPos pos, BlockState state) {
        super(resolveType(state), pos, state);
        this.containerBlock = resolveContainer(state);
        this.spec = resolveInitialSpec(this.containerBlock);
        int size = this.containerBlock != null ? this.containerBlock.getSlotCount() : DEFAULT_SLOT_COUNT;
        this.items = NonNullList.withSize(size, ItemStack.EMPTY);
        this.defaultAnimation = resolveDefaultAnimName(this.spec);
    }

    private static CustomContainerBlock resolveContainer(BlockState state) {
        if (state.getBlock() instanceof CustomContainerBlock c) {
            return c;
        }
        return null;
    }

    private static ContainerSpec resolveInitialSpec(CustomContainerBlock container) {
        if (container != null) {
            return container.getSpec();
        }
        return null;
    }

    @Nullable
    private static String resolveDefaultAnimName(@Nullable ContainerSpec spec) {
        if (spec != null && spec.geoModel() != null) {
            String def = spec.geoModel().defaultAnimation();
            if (def != null && !def.isBlank()) {
                return def;
            }
        }
        return null;
    }

    private static BlockEntityType<?> resolveType(BlockState state) {
        if (state.getBlock() instanceof CustomContainerBlock container) {
            BlockEntityType<CustomContainerBlockEntity> type = CustomContainerRegistry.TYPE_BY_BLOCK.get(container);
            if (type != null) { return type; }
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "No block entity type registered for container " + container.getContainerId() + " - using fallback");
        }
        return BlockEntityType.BARREL;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, (NonNullList<ItemStack>) items, registries);
        if (energyStored > 0) {
            tag.putInt(TAG_ENERGY, energyStored);
        }
        if (!fluidId.isEmpty() && fluidAmount > 0) {
            tag.putString(TAG_FLUID_ID, fluidId);
            tag.putInt(TAG_FLUID_AMOUNT, fluidAmount);
        }
        if (progress > MIN_PROGRESS) {
            tag.putFloat(TAG_PROGRESS, progress);
        }
        if (!extraNbt.isEmpty()) {
            tag.put(TAG_EXTRA, extraNbt);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        ContainerHelper.loadAllItems(tag, (NonNullList<ItemStack>) items, registries);
        extraNbt = tag.getCompound(TAG_EXTRA);
        energyStored = tag.getInt(TAG_ENERGY);
        fluidId = tag.getString(TAG_FLUID_ID);
        if (!fluidId.isEmpty() && !fluidId.contains(":")) {
            fluidId = "minecraft:" + fluidId;
        }
        fluidAmount = tag.getInt(TAG_FLUID_AMOUNT);
        progress = tag.getFloat(TAG_PROGRESS);
        clampMachineState();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    private void clampMachineState() {
        ContainerSpec spec = resolveSpec();
        if (energyStored > spec.energyCapacity()) {
            energyStored = spec.energyCapacity();
        }
        if (energyStored < 0) {
            energyStored = 0;
        }
        if (fluidAmount > spec.fluidCapacity()) {
            fluidAmount = spec.fluidCapacity();
        }
        if (fluidAmount < 0 || fluidId.isEmpty()) {
            fluidAmount = 0;
            fluidId = "";
        }
        if (progress < MIN_PROGRESS) {
            progress = 0f;
        } else if (progress > MAX_PROGRESS) {
            progress = 1f;
        }
    }

    private ContainerSpec resolveSpec() {
        // Prefer the block's live spec: /lt reload swaps it via CustomContainerBlock.rebind,
        // while this.spec is the snapshot captured when the block entity was constructed.
        if (this.containerBlock != null) {
            ContainerSpec live = this.containerBlock.getSpec();
            if (live != null) {
                return live;
            }
        }
        if (this.spec != null) {
            return this.spec;
        }
        BlockState currentBlockState = getBlockState();
        if (currentBlockState != null && currentBlockState.getBlock() instanceof CustomContainerBlock container) {
            return container.getSpec();
        }
        if (level != null && level.getBlockState(worldPosition).getBlock() instanceof CustomContainerBlock container) {
            return container.getSpec();
        }
        return new ContainerSpec(DEFAULT_ROWS, DEFAULT_COLS, "packed", null, DEFAULT_USE_DISTANCE,
                null, null, null, 0, 0, 0, 0, List.of(), null, false, null, false);
    }

    // ===== Machine state accessors (Lua + GUI DataSlots + capabilities) =====

    public int getEnergyCapacity() {
        return resolveSpec().energyCapacity();
    }

    public int getEnergyMaxReceive() {
        return resolveSpec().energyMaxReceive();
    }

    public int getEnergyMaxExtract() {
        return resolveSpec().energyMaxExtract();
    }

    public void setEnergyStored(int amount) {
        energyStored = Math.max(0, Math.min(amount, getEnergyCapacity()));
        setChanged();
    }

    public int getFluidAmount() {
        return fluidAmount;
    }

    public int getFluidCapacity() {
        return resolveSpec().fluidCapacity();
    }

    public String getFluidId() {
        return fluidId;
    }

    public void setFluid(String id, int amount) {
        int capacity = getFluidCapacity();
        if (capacity <= 0) {
            fluidId = "";
            fluidAmount = 0;
            return;
        }
        if (id == null || id.isBlank()) {
            fluidId = "";
            fluidAmount = 0;
        } else {
            fluidId = id.contains(":") ? id : "minecraft:" + id;
            fluidAmount = Math.max(0, Math.min(amount, capacity));
        }
        setChanged();
    }

    public float getProgress() {
        return progress;
    }

    public void setProgress(float value) {
        progress = value < 0f ? 0f : Math.min(value, 1f);
        setChanged();
    }

    /** Extra NBT written by Lua via World:SetBlockEntityData (preserved across saves). */
    @NotNull
    public CompoundTag getExtraNbt() {
        return extraNbt;
    }

    public void setExtraNbt(@NotNull CompoundTag extraNbt) {
        this.extraNbt = extraNbt;
        setChanged();
    }

    public int getCustomNumericValue(@Nullable String key) {
        if (key == null || extraNbt == null) { return 0; }
        if (extraNbt.contains(key, Tag.TAG_INT)) {
            return extraNbt.getInt(key);
        } else if (extraNbt.contains(key, Tag.TAG_DOUBLE)) {
            return (int) Math.round(extraNbt.getDouble(key));
        } else if (extraNbt.contains(key, Tag.TAG_FLOAT)) {
            return Math.round(extraNbt.getFloat(key));
        } else if (extraNbt.contains(key, Tag.TAG_LONG)) {
            return (int) extraNbt.getLong(key);
        }
        return 0;
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (isSlotLocked(slot)) {
            return ItemStack.EMPTY;
        }
        return ContainerHelper.removeItem((NonNullList<ItemStack>) items, slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (isSlotLocked(slot)) {
            return ItemStack.EMPTY;
        }
        return ContainerHelper.takeItem((NonNullList<ItemStack>) items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot >= 0 && slot < items.size()) {
            // Locked slots are read-only at the container level too - the GUI
            // already refuses them via ContainerFilteredSlot, this closes the
            // hopper/pipe/automation paths that bypass the menu entirely.
            if (!stack.isEmpty() && isSlotLocked(slot)) {
                fireRejected(stack, slot);
                return;
            }
            // Lua-defined container rule: rejected items never enter the container.
            if (!stack.isEmpty() && !acceptsStack(stack)) {
                fireRejected(stack, slot);
                return;
            }
            items.set(slot, stack);
            if (!stack.isEmpty() && stack.getCount() > stack.getMaxStackSize()) {
                stack.setCount(stack.getMaxStackSize());
            }
            setChanged();
        }
    }

    /** True when the Lua builder locked this slot (read-only storage). */
    public boolean isSlotLocked(int slot) {
        return resolveSpec().lockedSlots().contains(slot);
    }

    /** Lua-defined container rule, shared by GUI clicks and external IItemHandler inserts. */
    public boolean acceptsStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) { return true; }
        if (this.containerBlock != null) {
            return this.containerBlock.acceptsItem(stack);
        }
        if (level != null && level.getBlockState(worldPosition).getBlock() instanceof CustomContainerBlock container) {
            return container.acceptsItem(stack);
        }
        return true;
    }

    private void fireRejected(ItemStack stack, int slot) {
        CustomContainerBlock container = this.containerBlock;
        if (container == null && level != null && level.getBlockState(worldPosition).getBlock() instanceof CustomContainerBlock c) {
            container = c;
        }
        if (container == null) { return; }
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        final int fx = worldPosition.getX();
        final int fy = worldPosition.getY();
        final int fz = worldPosition.getZ();
        final CustomContainerBlock finalContainer = container;
        ContainerEvents.post(EventNames.CONTAINER_ITEM_REJECTED, engine -> {
            ILuaTable payload = ContainerEvents.basePayload(engine, finalContainer, fx, fy, fz);
            payload.rawset("ItemId", engine.wrapString(itemId));
            payload.rawset("Count", engine.wrapNumber(stack.getCount()));
            payload.rawset("Slot", engine.wrapNumber(slot));
            return payload;
        });
        LuaTweakerLog.get().info(LogStage.SYSTEM,
                "Container " + container.getContainerId() + " rejected item " + itemId + " (slot " + slot + ")");
    }

    // ===== IItemHandler (external mods: pipes, automation, scanner tools) =====

    public int getSlots() {
        return items.size();
    }

    public ItemStack getStackInSlot(int slot) {
        return getItem(slot);
    }

    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!canInsert(slot, stack, simulate)) {
            return stack;
        }
        ItemStack existing = getItem(slot);
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
            return stack;
        }
        int space = Math.min(stack.getMaxStackSize(), getSlotLimit(slot)) - existing.getCount();
        if (space <= 0) {
            return stack;
        }
        return mergeInto(slot, stack, existing, Math.min(space, stack.getCount()), simulate);
    }

    private boolean canInsert(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || slot < 0 || slot >= items.size()) {
            return false;
        }
        if (isSlotLocked(slot) || !acceptsStack(stack)) {
            if (!simulate) {
                fireRejected(stack, slot);
            }
            return false;
        }
        return true;
    }

    private ItemStack mergeInto(int slot, ItemStack stack, ItemStack existing, int taken, boolean simulate) {
        ItemStack remainder = stack.copy();
        remainder.shrink(taken);
        if (!simulate) {
            if (existing.isEmpty()) {
                setItem(slot, stack.copyWithCount(taken));
            } else {
                existing.grow(taken);
                setChanged();
            }
        }
        return remainder;
    }

    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0 || slot < 0 || slot >= items.size()) { return ItemStack.EMPTY; }
        if (isSlotLocked(slot)) {
            return ItemStack.EMPTY;
        }
        ItemStack existing = getItem(slot);
        if (existing.isEmpty()) { return ItemStack.EMPTY; }
        int taken = Math.min(amount, existing.getCount());
        ItemStack result = existing.copyWithCount(taken);
        if (!simulate) {
            existing.shrink(taken);
            if (existing.isEmpty()) {
                setItem(slot, ItemStack.EMPTY);
            } else {
                setChanged();
            }
        }
        return result;
    }

    public int getSlotLimit(int slot) {
        return getMaxStackSize();
    }

    public boolean isItemValid(int slot, ItemStack stack) {
        return !isSlotLocked(slot) && acceptsStack(stack);
    }

    @Override
    public boolean stillValid(Player player) {
        if (level == null || !Objects.equals(level.getBlockEntity(worldPosition), this)) {
            return false;
        }
        double distance = DEFAULT_USE_DISTANCE;
        if (level.getBlockState(worldPosition).getBlock() instanceof CustomContainerBlock container) {
            distance = container.getUseDistance();
        }
        return player.distanceToSqr(worldPosition.getX() + BLOCK_CENTER_OFFSET, worldPosition.getY() + BLOCK_CENTER_OFFSET, worldPosition.getZ() + BLOCK_CENTER_OFFSET) <= distance * distance;
    }

    // ===== Energy Storage (common primitives) =====

    public int receiveEnergy(int maxReceive, boolean simulate) {
        int rate = getEnergyMaxReceive();
        if (rate <= 0 || maxReceive <= 0) {
            return 0;
        }
        int capacity = getEnergyCapacity();
        int space = capacity - energyStored;
        if (space <= 0) {
            return 0;
        }
        int accepted = Math.min(Math.min(maxReceive, rate), space);
        if (!simulate) {
            energyStored += accepted;
            setChanged();
        }
        return accepted;
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        int rate = getEnergyMaxExtract();
        if (rate <= 0 || maxExtract <= 0 || energyStored <= 0) {
            return 0;
        }
        int taken = Math.min(Math.min(maxExtract, rate), energyStored);
        if (!simulate) {
            energyStored -= taken;
            setChanged();
        }
        return taken;
    }

    public int getEnergyStored() {
        return energyStored;
    }

    public int getMaxEnergyStored() {
        return getEnergyCapacity();
    }

    public boolean canExtract() {
        return getEnergyMaxExtract() > 0;
    }

    public boolean canReceive() {
        return getEnergyMaxReceive() > 0;
    }

    // ===== Fluid Storage (common primitives) =====
    public int fillFluid(String incoming, int amount, boolean execute) {
        if (incoming == null || incoming.isEmpty() || getFluidCapacity() <= 0 || amount <= 0) {
            return 0;
        }
        String normalized = incoming.contains(":") ? incoming : "minecraft:" + incoming;
        if (!fluidId.isEmpty() && !fluidId.equals(normalized)) {
            return 0;
        }
        int space = getFluidCapacity() - fluidAmount;
        int accepted = Math.min(amount, space);
        if (accepted <= 0) {
            return 0;
        }
        if (execute) {
            fluidId = normalized;
            fluidAmount += accepted;
            setChanged();
        }
        return accepted;
    }

    public int drainFluid(int maxDrain, boolean execute) {
        if (maxDrain <= 0 || fluidId.isEmpty() || fluidAmount <= 0) {
            return 0;
        }
        int taken = Math.min(maxDrain, fluidAmount);
        if (execute) {
            fluidAmount -= taken;
            if (fluidAmount <= 0) {
                fluidId = "";
            }
            setChanged();
        }
        return taken;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        int[] result = new int[items.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = i;
        }
        return result;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return isItemValid(slot, stack);
    }

    @Override
    public boolean canPlaceItemThroughFace(int index, ItemStack itemStack, @Nullable Direction direction) {
        return canPlaceItem(index, itemStack);
    }

    @Override
    public boolean canTakeItemThroughFace(int index, ItemStack itemStack, Direction direction) {
        return !isSlotLocked(index);
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    // ===== Lua machine behavior (server tick) =====

    /**
     * Calls the Lua {@code :OnTick} handler once per tick with a data table
     * (X, Y, Z, Energy, EnergyCapacity, FluidId, FluidAmount, FluidCapacity,
     * Progress). The handler reads and writes the block entity through the World
     * APIs. The engine never implements machine/pipe semantics itself - that is
     * Lua/addon territory.
     */
    Map<String, Object> machineSnapshot(BlockPos pos) {
        return Map.of(
                "X", pos.getX(), "Y", pos.getY(), "Z", pos.getZ(),
                "Energy", energyStored, "EnergyCapacity", getEnergyCapacity(),
                "FluidId", fluidId, "FluidAmount", fluidAmount, "FluidCapacity", getFluidCapacity(),
                "Progress", progress);
    }

    public static void machineTick(Level level, BlockPos pos,
                                   BlockState state, CustomContainerBlockEntity be) {
        if (level.isClientSide() || be.isRemoved()) {
            return;
        }
        int interval = CustomContainerRegistry.TICK_INTERVALS.getOrDefault(state.getBlock(), 1);
        if (interval > 1 && Math.floorMod(level.getGameTime(), interval) != 0) {
            return;
        }
        BiConsumer<Object, Object> handler = be.resolveSpec().tickHandler();
        if (handler == null) {
            return;
        }
        Map<String, Object> data = be.machineSnapshot(pos);
        CallbackFirewall.run(() -> handler.accept(data, null),
                LogStage.SYSTEM, () -> "Failed Lua onTick handler at " + pos);
    }

    @Override
    @NotNull
    public Component getDisplayName() {
        if (this.containerBlock != null) {
            return Component.literal(this.containerBlock.getContainerTitle());
        }
        if (level != null && level.getBlockState(worldPosition).getBlock() instanceof CustomContainerBlock container) {
            return Component.literal(container.getContainerTitle());
        }
        return Component.translatable("container.luatweaker.container");
    }

    @Override
    @NotNull
    public AbstractContainerMenu createMenu(int containerId, @NotNull Inventory playerInventory, @NotNull Player player) {
        MenuType<CustomContainerMenu> type = null;
        int rows = DEFAULT_ROWS;
        int cols = DEFAULT_COLS;
        Map<Integer, int[]> slotPositions = null;
        Set<Integer> lockedSlots = null;
        boolean manualSlots = false;
        CustomContainerBlock container = this.containerBlock;
        if (container == null && level != null && level.getBlockState(worldPosition).getBlock() instanceof CustomContainerBlock c) {
            container = c;
        }
        if (container != null) {
            rows = container.getRows();
            cols = container.getCols();
            slotPositions = container.getSpec().slotPositions();
            lockedSlots = container.getSpec().lockedSlots();
            manualSlots = container.getSpec().manualSlots();
            String cid = container.getContainerId();
            ResourceLocation id = cid.contains(":") ? ResourceLocation.tryParse(cid) : ResourceLocation.fromNamespaceAndPath("luatweaker", cid);
            if (id != null) {
                type = CustomContainerRegistry.CONTAINER_MENUS.get(id);
            }
        }
        return new CustomContainerMenu(type, containerId, playerInventory, this, rows, cols, slotPositions, lockedSlots, manualSlots);
    }
}






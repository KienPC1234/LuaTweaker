package com.luatweaker.interaction;

import com.luatweaker.api.interaction.IInteractableBlock;
import com.luatweaker.api.interaction.IInteractableItem;
import com.luatweaker.api.pal.IPlatformTransfer;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Pins the World:GetContainer facade and its slot operations. */
class WorldContainerBindingTest {

    private final List<String> calls = new ArrayList<>();
    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        InteractionLuaBinding.registerBindings(engine);
        Platform.setInteraction(new ContainerInteraction(calls));
        Platform.setTransferCapability(new RecordingTransfer(calls));
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
        Platform.setInteraction(null);
        Platform.setTransferCapability(null);
    }

    @Test
    void containerExposesSlotReadsExtractionAndInsertion() {
        engine.executeStringOrThrow("""
                local inv = World:GetContainer('minecraft:the_nether', {X=10, Y=20, Z=30})
                assert(inv ~= nil, 'container handle expected')
                local slot = inv:GetSlot(0)
                assert(slot ~= nil and slot.Id == 'minecraft:diamond' and slot.Count == 1,
                    'GetSlot must expose the wrapped item')
                local slots = inv:GetSlots()
                assert(#slots == 1 and slots[1].Id == 'minecraft:diamond',
                    'GetSlots must expose the capability slot snapshot')
                local extracted = inv:ExtractItem(0, 2)
                assert(extracted ~= nil and extracted.Id == 'minecraft:diamond' and extracted.Count == 2,
                    'ExtractItem must return the removed stack snapshot')
                assert(inv:InsertItem(1, 'minecraft:stone', 3) == 3,
                    'InsertItem(slot, itemId, count) must return the accepted count')
                """, "world_get_container");

        Assertions.assertAll("container handle must use the block/capability bridge",
                () -> Assertions.assertEquals(
                        List.of("resolve dim=minecraft:the_nether x=10,y=20,z=30",
                                "extract slot=0 count=2",
                                "insert dim=minecraft:the_nether x=10,y=20,z=30 slot=1 item=minecraft:stone count=3"),
                        calls,
                        "GetContainer must honor the dimension prefix and extract/insert must use the block position"));
    }

    private static final class ContainerInteraction implements MockPlatformInteraction {
        private final List<String> calls;

        ContainerInteraction(List<String> calls) {
            this.calls = calls;
        }

        @Override
        public IInteractableBlock getInteractableBlock(String dimension, int x, int y, int z) {
            calls.add("resolve dim=" + dimension + " x=" + x + ",y=" + y + ",z=" + z);
            return new MockBlock(calls, dimension);
        }

        @Override
        public IInteractableItem getInteractableItem(Object entityOrBlock, int slot) {
            return new MockItem(slot);
        }
    }

    private static final class MockBlock implements IInteractableBlock {
        private final List<String> calls;
        private final String dimension;

        MockBlock(List<String> calls, String dimension) {
            this.calls = calls;
            this.dimension = dimension;
        }

        @Override public @NotNull String getId() { return "minecraft:chest"; }
        @Override public void setId(@NotNull String id) { }
        @Override public int getX() { return 10; }
        @Override public int getY() { return 20; }
        @Override public int getZ() { return 30; }
        @Override public @NotNull String getDimension() { return dimension; }
        @Override public boolean breakBlock() { return true; }
        @Override public boolean useBlock(@NotNull Object actor) { return true; }
        @Override public @NotNull Object getRawBlockState() { return this; }

        @Override
        public List<Map<String, Object>> getItemSlots(String side) {
            return List.of(Map.of("Slot", 0, "Id", "minecraft:diamond", "Count", 1));
        }

        @Override
        public Map<String, Object> extractItem(int slot, int count, String side) {
            calls.add("extract slot=" + slot + " count=" + count);
            return Map.of("Slot", slot, "Id", "minecraft:diamond", "Count", count);
        }
    }

    private static final class MockItem implements IInteractableItem {
        private final int slot;

        MockItem(int slot) {
            this.slot = slot;
        }

        @Override public @NotNull String getId() { return "minecraft:diamond"; }
        @Override public int getCount() { return 1; }
        @Override public void setCount(int count) { }
        @Override public int getSlot() { return slot; }
        @Override public void setSlot(int newSlot) { }
        @Override public String getOwnerUuid() { return null; }
        @Override public boolean useItem(@NotNull Object actorEntity) { return false; }
        @Override public boolean drop(@NotNull Object actorEntity, int count) { return false; }
        @Override public @NotNull Object getRawItemStack() { return "mock_item"; }
    }

    private static final class RecordingTransfer implements IPlatformTransfer {
        private final List<String> calls;

        RecordingTransfer(List<String> calls) {
            this.calls = calls;
        }

        @Override public int simulateInsertEnergy(String dimension, int x, int y, int z,
                int amount, String side) { return 0; }
        @Override public int simulateExtractEnergy(String dimension, int x, int y, int z,
                int amount, String side) { return 0; }
        @Override public int simulateFillFluid(String dimension, int x, int y, int z,
                String fluidId, int amount, String side) { return 0; }
        @Override public int simulateDrainFluid(String dimension, int x, int y, int z,
                String fluidId, int amount, String side) { return 0; }
        @Override public @Nullable Map<String, Object> simulateExtractItem(String dimension,
                int x, int y, int z, int slot, int count, String side) { return null; }

        @Override
        public int insertItemAtSlot(String dimension, int x, int y, int z, int slot,
                                    String itemId, int count, String side, boolean simulate) {
            calls.add("insert dim=" + dimension + " x=" + x + ",y=" + y + ",z=" + z
                    + " slot=" + slot + " item=" + itemId + " count=" + count);
            return count;
        }
    }
}

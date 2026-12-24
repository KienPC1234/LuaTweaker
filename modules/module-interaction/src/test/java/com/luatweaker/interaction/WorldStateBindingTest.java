package com.luatweaker.interaction;

import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** World block-state and block-entity helpers must accept position tables and dimensions. */
class WorldStateBindingTest {

    private final List<String> calls = new ArrayList<>();
    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        InteractionLuaBinding.registerBindings(engine);
        Platform.setInteraction(new RecordingInteraction(calls));
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
        Platform.setInteraction(null);
    }

    @Test
    void stateAndBlockEntityHelpersAcceptPosTablesAndDimensionPrefixes() {
        engine.executeStringOrThrow("""
                local s = World:GetBlockState({X=1, Y=2, Z=3})
                assert(s.Id == 'minecraft:stone')
                local n = World:SetBlockState('minecraft:the_nether', {X=4, Y=5, Z=6}, 'minecraft:netherrack', {axis='x'})
                assert(n == true)
                local d = World:GetBlockEntityData({X=1, Y=2, Z=3})
                assert(d.Energy == 7)
                local ok = World:SetBlockEntityData('minecraft:the_end', {X=8, Y=9, Z=10}, {Energy=5})
                assert(ok == true)
                local ejected = World:EjectContainerItem({X=1, Y=2, Z=3}, 2, 4)
                assert(ejected == true)
                """, "world_state_pos_tables");

        Assertions.assertEquals(List.of(
                "state minecraft:overworld 1,2,3",
                "setState minecraft:the_nether 4,5,6 minecraft:netherrack props=1",
                "data minecraft:overworld 1,2,3",
                "setData minecraft:the_end 8,9,10",
                "eject minecraft:overworld 1,2,3 slot=2 count=4"),
                calls,
                "position tables and leading dimensions must reach the platform with the right coordinates");
    }

    private static final class RecordingInteraction implements MockPlatformInteraction {
        private final List<String> calls;

        RecordingInteraction(List<String> calls) {
            this.calls = calls;
        }

        @Override
        public Map<String, Object> getBlockState(String dimension, int x, int y, int z) {
            calls.add("state " + dimension + " " + x + "," + y + "," + z);
            return Map.of("Id", "minecraft:stone");
        }

        @Override
        public boolean setBlockState(String dimension, int x, int y, int z, String blockId,
                                     Map<String, Object> properties) {
            calls.add("setState " + dimension + " " + x + "," + y + "," + z + " " + blockId
                    + " props=" + (properties == null ? 0 : properties.size()));
            return true;
        }

        @Override
        public Map<String, Object> getBlockEntityData(String dimension, int x, int y, int z) {
            calls.add("data " + dimension + " " + x + "," + y + "," + z);
            return Map.of("Energy", 7);
        }

        @Override
        public boolean setBlockEntityData(String dimension, int x, int y, int z,
                                          Map<String, Object> data) {
            calls.add("setData " + dimension + " " + x + "," + y + "," + z);
            return true;
        }

        @Override
        public boolean ejectContainerItem(String dimension, int x, int y, int z, int slot, int count) {
            calls.add("eject " + dimension + " " + x + "," + y + "," + z + " slot=" + slot + " count=" + count);
            return true;
        }
    }
}

package com.luatweaker.loot;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Verifies the new loot primitives are reachable through the Lua binding. */
class LootLuaBindingTest {

    private static final String ZOMBIE = "minecraft:zombie";
    private static final String STONE = "minecraft:stone";
    private static final String DIAMOND = "minecraft:diamond";

    private ILuaEngine engine;
    private LootServiceImpl service;

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        service = new LootServiceImpl();
        LootLuaBinding.registerBindings(engine, service);
    }

    @Test
    void clearAndBlockRemovalAreCallableFromLua() {
        engine.executeStringOrThrow("""
                Loot:AddMobDrop('minecraft:zombie', 'minecraft:diamond', 0.5, 1, 2, 0)
                Loot:SetBlockDrop('minecraft:stone', 'minecraft:diamond', 0, nil)
                Loot:ClearMobDrops('minecraft:zombie')
                Loot:ClearBlockDrops('minecraft:stone')
                """, "LootClearLuaTest");

        assertAll("Lua loot clear/remove primitives must reach the service",
                () -> assertEquals(2, service.getPendingRemovals().size(),
                        "ClearMobDrops and ClearBlockDrops must each record a removal"),
                () -> assertFalse(service.getPendingBlockDrops().containsKey(STONE),
                        "ClearBlockDrops must drop the pending block override"),
                () -> assertFalse(service.getPendingMobDrops().containsKey(ZOMBIE),
                        "ClearMobDrops must drop the pending mob drops"));
    }

    @Test
    void removeBlockDropIsCallableFromLua() {
        engine.executeStringOrThrow("""
                Loot:SetBlockDrop('minecraft:stone', 'minecraft:diamond', 0, nil)
                Loot:RemoveBlockDrop('minecraft:stone', 'minecraft:diamond')
                """, "LootRemoveBlockLuaTest");

        assertAll("Lua RemoveBlockDrop must remove the pending override",
                () -> assertFalse(service.getPendingBlockDrops().containsKey(STONE),
                        "the pending block override must be gone"),
                () -> assertEquals(new LootServiceImpl.RemovalEntry("block:" + STONE, DIAMOND),
                        service.getPendingRemovals().get(0),
                        "the removal must target the block and item"));
    }
}

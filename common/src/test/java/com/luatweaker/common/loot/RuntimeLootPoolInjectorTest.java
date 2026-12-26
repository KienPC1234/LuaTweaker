package com.luatweaker.common.loot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Unit tests for pure target-matching helpers in {@link RuntimeLootPoolInjector}. */
class RuntimeLootPoolInjectorTest {

    @Test
    void resolvesVanillaEntityIdFromTablePath() {
        assertEquals("minecraft:zombie",
                RuntimeLootPoolInjector.resolveEntityIdFromTable("minecraft", "entities/zombie"),
                "vanilla entity table path must resolve to entity id");
    }

    @Test
    void resolvesModdedEntityIdFromTablePath() {
        assertEquals("examplemod:crystal_golem",
                RuntimeLootPoolInjector.resolveEntityIdFromTable("examplemod", "entities/crystal_golem"),
                "modded entity table path must preserve namespace");
    }

    @Test
    void ignoresNonEntityTablePaths() {
        assertNull(RuntimeLootPoolInjector.resolveEntityIdFromTable("minecraft", "chests/simple_dungeon"),
                "chest table path must not resolve as entity id");
    }

    @Test
    void normalizesUnnamespacedChestTableId() {
        assertEquals("minecraft:chests/simple_dungeon",
                RuntimeLootPoolInjector.normalizeTableId("chests/simple_dungeon"),
                "table id without namespace must default to minecraft");
    }

    @Test
    void preservesNamespacedChestTableId() {
        assertEquals("examplemod:chests/vault",
                RuntimeLootPoolInjector.normalizeTableId("examplemod:chests/vault"),
                "table id with namespace must stay unchanged");
    }

    @Test
    void clampsChanceToPositiveWeight() {
        assertEquals(1, RuntimeLootPoolInjector.chanceToWeight(0.001),
                "tiny positive chance must yield minimum weight of 1");
    }

    @Test
    void convertsFullChanceToHundredWeight() {
        assertEquals(100, RuntimeLootPoolInjector.chanceToWeight(1.0),
                "full chance must yield weight of 100");
    }
}

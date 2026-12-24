package com.luatweaker.common.registry;

import com.luatweaker.common.support.MinecraftBootstrapExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the registry platform enumerates vanilla Minecraft registries using
 * normalized namespace:path ids and always reports the dynamic alias keys.
 */
@ExtendWith(MinecraftBootstrapExtension.class)
class MinecraftRegistryPlatformTest {

    private static final String ITEM_ALIAS = "ItemId";
    private static final String BLOCK_ALIAS = "BlockId";
    private static final String ENTITY_ALIAS = "EntityId";
    private static final String DIRT_ID = "minecraft:dirt";
    private static final String STONE_ID = "minecraft:stone";
    private static final String ZOMBIE_ID = "minecraft:zombie";

    @Test
    void snapshotContainsVanillaDirtItem() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        assertTrue(snapshot.get(ITEM_ALIAS).contains(DIRT_ID),
                "ItemId enum must include minecraft:dirt");
    }

    @Test
    void snapshotContainsVanillaStoneBlock() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        assertTrue(snapshot.get(BLOCK_ALIAS).contains(STONE_ID),
                "BlockId enum must include minecraft:stone");
    }

    @Test
    void snapshotContainsVanillaZombieEntity() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        assertTrue(snapshot.get(ENTITY_ALIAS).contains(ZOMBIE_ID),
                "EntityId enum must include minecraft:zombie");
    }

    @Test
    void snapshotIncludesStaticAndDynamicAliasKeys() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        for (String alias : List.of(ITEM_ALIAS, BLOCK_ALIAS, ENTITY_ALIAS, "MobEffectId", "PotionId",
                "FluidId", "SoundId", "ParticleId", "AttributeId", "CreativeTabId",
                "BiomeId", "EnchantmentId", "DamageTypeId", "DimensionId")) {
            assertTrue(snapshot.containsKey(alias), "snapshot must expose alias " + alias);
        }
    }

    @Test
    void snapshotIncludesTagAliasKeys() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        for (String alias : List.of("ItemTag", "BlockTag", "EntityTag", "FluidTag", "BiomeTag")) {
            assertTrue(snapshot.containsKey(alias), "snapshot must expose tag alias " + alias);
        }
    }

    @Test
    void snapshotUsesNormalizedIdsOnly() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        for (String id : snapshot.get(ITEM_ALIAS)) {
            assertTrue(id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"),
                    "registry id must be normalized namespace:path, got: " + id);
        }
    }

    @Test
    void snapshotDoesNotContainDuplicateItemIds() {
        Map<String, List<String>> snapshot = new MinecraftRegistryPlatform().snapshotRegistryIds();
        List<String> itemIds = snapshot.get(ITEM_ALIAS);
        assertEquals(itemIds.stream().distinct().count(), itemIds.size(),
                "item registry snapshot must not contain duplicates");
    }
}

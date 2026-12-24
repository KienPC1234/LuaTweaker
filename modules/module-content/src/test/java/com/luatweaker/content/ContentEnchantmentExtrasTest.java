package com.luatweaker.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies enchantment tag helpers, register aliases and fail-fast argument validation. */
class ContentEnchantmentExtrasTest extends ContentFixture {

    private static final String EFFECTS_KEY = "effects";
    private static final String KNOCKBACK_KEY = "minecraft:knockback";

    @Test
    void lowercaseRegisterExclusiveWithTagsAndKnockbackPerLevelWork() {
        engine.executeStringOrThrow("""
                Content.NewEnchantment('mymod:frost_edge')
                    :description('Frost Edge')
                    :supportedItems('#minecraft:enchantable/sword')
                    :exclusiveWith('#minecraft:exclusive_set/damage')
                    :knockback(1.0, 0.5)
                    :tag('in_enchanting_table')
                    :tags({ 'non_treasure', 'mymod:custom_group' })
                    :register()
                """, "EnchantmentLowercaseRegister");

        String written = datapackService.getVirtualFiles().get("data/mymod/enchantment/frost_edge.json");
        JsonObject json = written == null ? new JsonObject()
                : JsonParser.parseString(written).getAsJsonObject();
        JsonObject value = knockbackValue(json);
        Assertions.assertAll("enchantment tags and effects",
                () -> assertEquals("#minecraft:exclusive_set/damage", json.get("exclusive_set").getAsString(),
                        "exclusiveWith must forward the exclusive set"),
                () -> assertEquals(1.0, value.get("base").getAsDouble(),
                        "knockback base value must be serialized"),
                () -> assertEquals(0.5, value.get("per_level_above_first").getAsDouble(),
                        "knockback per-level value must be serialized"),
                () -> assertTrue(tagFileContains("data/minecraft/tags/enchantment/in_enchanting_table.json",
                        "mymod:frost_edge"),
                        "tag shorthand must target the minecraft enchantment tag"),
                () -> assertTrue(tagFileContains("data/minecraft/tags/enchantment/non_treasure.json",
                        "mymod:frost_edge"), "tags table entries must be added"),
                () -> assertTrue(tagFileContains("data/mymod/tags/enchantment/custom_group.json",
                        "mymod:frost_edge"), "namespaced tags must keep their namespace"));
    }

    @Test
    void missingEffectArgumentsFailLoudly() {
        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow("""
                        Content.NewEnchantment('mymod:no_damage_arg')
                            :description('No Arg')
                            :supportedItems('minecraft:iron_sword')
                            :damage()
                            :Register()
                        """, "EnchantmentMissingDamageArg"),
                "damage() without a base value must fail loudly");
    }

    @Test
    void invalidEnchantmentIdFailsAtCreation() {
        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow(
                        "Content.NewEnchantment('Bad Id'):supportedItems('minecraft:iron_sword')",
                        "EnchantmentInvalidId"),
                "an invalid resource id must be rejected before the builder is returned");
    }

    @Test
    void datapackAddTagAcceptsSingleStringValue() {
        engine.executeStringOrThrow("""
                datapack:addTag('enchantment', 'minecraft:in_enchanting_table', 'mymod:solo_enchant')
                """, "DatapackAddTagSingle");

        assertTrue(tagFileContains("data/minecraft/tags/enchantment/in_enchanting_table.json",
                "mymod:solo_enchant"),
                "addTag must accept a single string value instead of silently ignoring it");
    }

    private static JsonObject knockbackValue(JsonObject json) {
        return json.getAsJsonObject(EFFECTS_KEY).getAsJsonArray(KNOCKBACK_KEY)
                .get(0).getAsJsonObject().getAsJsonObject("effect")
                .getAsJsonObject("value");
    }

    private boolean tagFileContains(String path, String value) {
        String tagJson = datapackService.getVirtualFiles().get(path);
        return tagJson != null && JsonParser.parseString(tagJson).getAsJsonObject()
                .getAsJsonArray("values").toString().contains(value);
    }
}

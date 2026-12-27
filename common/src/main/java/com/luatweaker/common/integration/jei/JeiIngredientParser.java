package com.luatweaker.common.integration.jei;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Parses Lua recipe ingredient specs lazily so custom items and datapack tags
 * registered after script load still resolve when JEI builds layouts.
 */
public final class JeiIngredientParser {

    private static final String KEY_COUNT = "count";
    private static final String KEY_CHANCE = "chance";
    private static final String KEY_TAG = "tag";
    private static final double MIN_CHANCE = 0.0;
    private static final double MAX_CHANCE = 1.0;

    private JeiIngredientParser() {
    }

    public static List<CustomJeiRegistry.JeiIngredientSpec> parseSpecs(@Nullable Object raw) {
        List<CustomJeiRegistry.JeiIngredientSpec> specs = new ArrayList<>();
        if (!(raw instanceof List<?> list)) {
            return specs;
        }
        for (Object obj : list) {
            CustomJeiRegistry.JeiIngredientSpec parsed = parseSingle(obj);
            if (parsed != null) {
                specs.add(parsed);
            }
        }
        return specs;
    }

    public static List<ItemStack> resolveStacks(CustomJeiRegistry.JeiIngredientSpec spec) {
        if (spec.isTag()) {
            return resolveTagStacks(spec.target(), spec.count());
        }
        ResourceLocation rl = ResourceLocation.tryParse(spec.target());
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return List.of();
        }
        return List.of(new ItemStack(BuiltInRegistries.ITEM.get(rl), spec.count()));
    }

    @Nullable
    private static CustomJeiRegistry.JeiIngredientSpec parseSingle(@Nullable Object raw) {
        if (raw instanceof String idStr && !idStr.isBlank()) {
            return fromString(idStr, 1, MAX_CHANCE);
        }
        return raw instanceof Map<?, ?> map ? parseMap(map) : null;
    }

    @Nullable
    private static CustomJeiRegistry.JeiIngredientSpec parseMap(Map<?, ?> map) {
        int count = map.get(KEY_COUNT) instanceof Number number ? Math.max(1, number.intValue()) : 1;
        double chance = map.get(KEY_CHANCE) instanceof Number number
                ? Math.max(MIN_CHANCE, Math.min(MAX_CHANCE, number.doubleValue())) : MAX_CHANCE;
        if (map.get(KEY_TAG) instanceof String tagStr && !tagStr.isBlank()) {
            return new CustomJeiRegistry.JeiIngredientSpec(tagStr.strip(), true, count, chance);
        }
        if (map.get("id") instanceof String idStr && !idStr.isBlank()) {
            return fromString(idStr, count, chance);
        }
        return null;
    }

    private static CustomJeiRegistry.JeiIngredientSpec fromString(String raw, int count, double chance) {
        String trimmed = raw.strip();
        if (trimmed.startsWith("#")) {
            return new CustomJeiRegistry.JeiIngredientSpec(trimmed.substring(1), true, count, chance);
        }
        return new CustomJeiRegistry.JeiIngredientSpec(trimmed, false, count, chance);
    }

    private static List<ItemStack> resolveTagStacks(String rawTag, int count) {
        ResourceLocation rl = ResourceLocation.tryParse(rawTag);
        if (rl == null) {
            return List.of();
        }
        TagKey<Item> tagKey = TagKey.create(Registries.ITEM, rl);
        List<ItemStack> stacks = new ArrayList<>();
        BuiltInRegistries.ITEM.getTag(tagKey).ifPresent(holders ->
                holders.forEach(holder -> stacks.add(new ItemStack(holder.value(), count))));
        return stacks;
    }
}

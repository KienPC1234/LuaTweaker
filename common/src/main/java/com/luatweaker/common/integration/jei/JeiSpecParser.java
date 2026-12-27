package com.luatweaker.common.integration.jei;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses the raw Lua spec tables handed to {@link CustomJeiRegistry} into the immutable
 * records JEI consumes.
 */
final class JeiSpecParser {

    private static final String DEFAULT_NAMESPACE = "luatweaker";
    private static final int DEFAULT_CATEGORY_WIDTH = 150;
    private static final int DEFAULT_CATEGORY_HEIGHT = 60;
    private static final int DEFAULT_TEX_SIZE = 256;
    private static final int DEFAULT_ARROW_DURATION = 40;
    private static final int DEFAULT_FLAME_DURATION = 300;
    private static final int DEFAULT_COOK_TIME = 100;
    private static final int NO_WIDGET_POSITION = -1;
    private static final String ROLE_INPUT = "INPUT";
    private static final String ROLE_OUTPUT = "OUTPUT";
    private static final String BG_STANDARD = "standard";
    private static final String BG_OUTPUT = "output";

    private JeiSpecParser() {}

    @Nullable
    static CustomJeiRegistry.CustomCategorySpec parseCategory(@Nullable Map<String, Object> spec) {
        if (spec == null) { return null; }
        String rawId = stringOr(spec.get("id"), "");
        if (rawId.isBlank()) { return null; }

        String titleStr = stringOr(spec.get("title"), rawId);
        boolean showMetaText = !Boolean.FALSE.equals(spec.get("showMetaText"));
        CustomJeiRegistry.CategoryDisplayOptions display = new CustomJeiRegistry.CategoryDisplayOptions(
                Math.max(0, intOr(spec.get("bgU"), 0)),
                Math.max(0, intOr(spec.get("bgV"), 0)),
                Math.max(1, intOr(spec.get("texWidth"), DEFAULT_TEX_SIZE)),
                Math.max(1, intOr(spec.get("texHeight"), DEFAULT_TEX_SIZE)),
                Math.max(1, intOr(spec.get("arrowDuration"), DEFAULT_ARROW_DURATION)),
                Math.max(1, intOr(spec.get("flameDuration"), DEFAULT_FLAME_DURATION)),
                showMetaText);
        return new CustomJeiRegistry.CustomCategorySpec(
                resolveUid(rawId),
                Component.literal(titleStr),
                stringOr(spec.get("icon"), "minecraft:furnace"),
                spec.get("bg") instanceof String bg ? bg : null,
                intOr(spec.get("width"), DEFAULT_CATEGORY_WIDTH),
                intOr(spec.get("height"), DEFAULT_CATEGORY_HEIGHT),
                extractStringList(spec.get("catalysts")),
                extractSlots(spec.get("slots")),
                intOr(spec.get("arrowX"), NO_WIDGET_POSITION),
                intOr(spec.get("arrowY"), NO_WIDGET_POSITION),
                intOr(spec.get("flameX"), NO_WIDGET_POSITION),
                intOr(spec.get("flameY"), NO_WIDGET_POSITION),
                display);
    }

    @Nullable
    static CustomJeiRegistry.CustomRecipeEntry parseRecipe(@Nullable String categoryId,
                                                           @Nullable Map<String, Object> recipe) {
        if (categoryId == null || recipe == null) { return null; }
        List<CustomJeiRegistry.JeiIngredientSpec> rawInputs = JeiIngredientParser.parseSpecs(recipe.get("inputs"));
        List<CustomJeiRegistry.JeiIngredientSpec> rawOutputs = JeiIngredientParser.parseSpecs(recipe.get("outputs"));
        List<List<ItemStack>> inputAlternatives = new ArrayList<>();
        List<ItemStack> inputs = new ArrayList<>();
        for (CustomJeiRegistry.JeiIngredientSpec spec : rawInputs) {
            List<ItemStack> resolved = JeiIngredientParser.resolveStacks(spec);
            if (!resolved.isEmpty()) {
                inputAlternatives.add(resolved);
                inputs.add(resolved.get(0));
            }
        }
        List<ItemStack> outputs = new ArrayList<>();
        List<Double> outputChances = new ArrayList<>();
        for (CustomJeiRegistry.JeiIngredientSpec spec : rawOutputs) {
            List<ItemStack> resolved = JeiIngredientParser.resolveStacks(spec);
            if (!resolved.isEmpty()) {
                outputs.add(resolved.get(0));
                outputChances.add(spec.chance());
            }
        }
        return new CustomJeiRegistry.CustomRecipeEntry(
                resolveUid(categoryId),
                inputs,
                outputs,
                floatOr(recipe.get("xp"), 0.0f),
                intOr(recipe.get("cookTime"), DEFAULT_COOK_TIME),
                inputAlternatives,
                outputChances,
                Math.max(0, intOr(recipe.get("energy"), 0)),
                extractStringList(recipe.get("tooltips")),
                rawInputs,
                rawOutputs);
    }

    /** Category / recipe / item ids without a namespace belong to LuaTweaker. */
    static ResourceLocation resolveUid(String rawId) {
        String fullId = rawId.contains(":") ? rawId : (DEFAULT_NAMESPACE + ":" + rawId);
        return ResourceLocation.parse(fullId);
    }

    private static String stringOr(@Nullable Object value, String fallback) {
        return value instanceof String str ? str : fallback;
    }

    private static int intOr(@Nullable Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static float floatOr(@Nullable Object value, float fallback) {
        return value instanceof Number number ? number.floatValue() : fallback;
    }

    private static List<String> extractStringList(@Nullable Object raw) {
        List<String> values = new ArrayList<>();
        if (!(raw instanceof List<?> list)) { return values; }
        for (Object obj : list) {
            if (obj instanceof String str && !str.isBlank()) { values.add(str); }
        }
        return values;
    }

    private static List<CustomJeiRegistry.JeiSlotSpec> extractSlots(@Nullable Object raw) {
        List<CustomJeiRegistry.JeiSlotSpec> slots = new ArrayList<>();
        if (!(raw instanceof List<?> list)) { return slots; }
        for (Object obj : list) {
            if (obj instanceof Map<?, ?> slot) { slots.add(slotFromMap(slot)); }
        }
        return slots;
    }

    private static CustomJeiRegistry.JeiSlotSpec slotFromMap(Map<?, ?> slot) {
        boolean defaultIsInput = !Boolean.FALSE.equals(slot.get("isInput"));
        String rawRole = stringOr(slot.get("role"), defaultIsInput ? ROLE_INPUT : ROLE_OUTPUT);
        String role = rawRole.strip().toUpperCase(Locale.ROOT);
        boolean isInput = ROLE_INPUT.equals(role);
        String defaultBg = ROLE_OUTPUT.equals(role) ? BG_OUTPUT : BG_STANDARD;
        String bg = stringOr(slot.get("background"), defaultBg).strip().toLowerCase(Locale.ROOT);
        return new CustomJeiRegistry.JeiSlotSpec(
                intOr(slot.get("x"), 0),
                intOr(slot.get("y"), 0),
                isInput,
                role,
                bg,
                stringOr(slot.get("name"), ""),
                stringOr(slot.get("tooltip"), ""));
    }
}

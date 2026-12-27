package com.luatweaker.content;

import com.google.gson.JsonObject;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Mutable data holder for one enchantment definition. Kept method-free on purpose: the Lua
 * binding mutates these fields, and {@link EnchantmentJson} owns all validation/rendering.
 */
final class EnchantmentConfig {

    private static final int DEFAULT_WEIGHT = 10;
    private static final int DEFAULT_MAX_LEVEL = 1;
    private static final int DEFAULT_COST_BASE = 1;
    private static final int DEFAULT_COST_PER_LEVEL = 11;
    private static final int DEFAULT_MAX_COST_BASE = 21;
    private static final int DEFAULT_ANVIL_COST = 1;
    private static final String DEFAULT_SLOT = "MAINHAND";
    private static final String DEFAULT_NAMESPACE = "luatweaker";
    private static final String TAG_PREFIX = "#";
    private static final String VANILLA_NAMESPACE = "minecraft";
    private static final String NAMESPACE_PATTERN = "[a-z0-9_.-]+";
    private static final String PATH_PATTERN = "[a-z0-9/._-]+";

    final String namespace;
    final String path;
    String descriptionText = "";
    String descriptionKey = "";
    boolean usesTranslation;
    String supportedItems = "";
    String primaryItems;
    int weight = DEFAULT_WEIGHT;
    int maxLevel = DEFAULT_MAX_LEVEL;
    EnchantmentJson.Cost minCost =
            new EnchantmentJson.Cost(DEFAULT_COST_BASE, DEFAULT_COST_PER_LEVEL);
    EnchantmentJson.Cost maxCost =
            new EnchantmentJson.Cost(DEFAULT_MAX_COST_BASE, DEFAULT_COST_PER_LEVEL);
    int anvilCost = DEFAULT_ANVIL_COST;
    List<String> slots = List.of(DEFAULT_SLOT);
    String exclusiveSet;
    boolean curse;
    final Set<String> tags = new LinkedHashSet<>();
    JsonObject effects = new JsonObject();

    EnchantmentConfig(@NotNull String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Enchantment id must not be blank");
        }
        String[] parts = parseId(id.trim());
        validateResourceParts(parts[0], parts[1]);
        this.namespace = parts[0];
        this.path = parts[1];
    }

    static void validateResourceParts(@NotNull String namespace, @NotNull String path) {
        requireSegment(namespace, "namespace", NAMESPACE_PATTERN);
        requireSegment(path, "path", PATH_PATTERN);
    }

    private static void requireSegment(String value, String label, String pattern) {
        if (value == null || value.isEmpty() || !value.matches(pattern)) {
            throw new IllegalArgumentException(
                    "Enchantment " + label + " is not a valid resource id segment: '" + value + "'");
        }
    }

    void addTag(@NotNull String rawTag) {
        String tag = rawTag.trim();
        if (tag.startsWith(TAG_PREFIX)) {
            tag = tag.substring(TAG_PREFIX.length());
        }
        if (tag.isEmpty()) {
            throw new IllegalArgumentException("Enchantment tag id must not be blank");
        }
        if (!tag.contains(":")) {
            tag = VANILLA_NAMESPACE + ":" + tag;
        }
        int colon = tag.indexOf(':');
        validateResourceParts(tag.substring(0, colon), tag.substring(colon + 1));
        tags.add(tag);
    }

    EnchantmentJson.Spec toSpec() {
        return new EnchantmentJson.Spec(namespace, path,
                usesTranslation ? null : descriptionText,
                usesTranslation ? descriptionKey : null,
                supportedItems, primaryItems, weight, maxLevel, minCost, maxCost, anvilCost,
                normalizeSlots(), exclusiveSet, effects);
    }

    private List<String> normalizeSlots() {
        if (slots == null) {
            return List.of();
        }
        return slots.stream().map(slot -> slot.toLowerCase(Locale.ROOT)).toList();
    }

    private static String[] parseId(String raw) {
        int colon = raw.indexOf(':');
        if (colon >= 0) {
            return new String[] { raw.substring(0, colon), raw.substring(colon + 1) };
        }
        return new String[] { DEFAULT_NAMESPACE, raw };
    }
}

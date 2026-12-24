package com.luatweaker.core.lsp;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates EmmyLua literal-type aliases for game content registries, split
 * into one stub file per registry family.
 *
 * <p>Each registry becomes one {@code ---@alias} whose members are normalized
 * {@code namespace:path} string literals. Every alias also ends with
 * {@code ---| string} so dynamically built ids do not trigger false type
 * errors while still showing suggestions. Tag aliases use the {@code #}
 * prefixed form (for example {@code "#minecraft:logs"}), and combined input
 * aliases such as {@code ItemInput = ItemId | ItemTag | string} are emitted
 * next to them.</p>
 */
public final class RegistryEnumStubGenerator {
    private static final String DEFAULT_NAMESPACE = "minecraft";
    private static final String TAG_ALIAS_SUFFIX = "Tag";
    private static final String TAG_PREFIX = "#";
    private static final String STRING_FALLBACK = "---| string\n";
    private static final String FILE_ITEMS = "items";
    private static final String FILE_BLOCKS = "blocks";
    private static final String FILE_ENTITIES = "entities";
    private static final String FILE_FLUIDS = "fluids";
    private static final String FILE_MOB_EFFECTS = "mob_effects";
    private static final String FILE_POTIONS = "potions";
    private static final String FILE_SOUNDS = "sounds";
    private static final String FILE_PARTICLES = "particles";
    private static final String FILE_ATTRIBUTES = "attributes";
    private static final String FILE_CREATIVE_TABS = "creative_tabs";
    private static final String FILE_BIOMES = "biomes";
    private static final String FILE_ENCHANTMENTS = "enchantments";
    private static final String FILE_DAMAGE_TYPES = "damage_types";
    private static final String FILE_DIMENSIONS = "dimensions";
    private static final int INITIAL_BUFFER_CAPACITY = 8192;

    private static final Map<String, String> FILE_BY_ALIAS = Map.ofEntries(
            Map.entry("ItemId", FILE_ITEMS),
            Map.entry("ItemTag", FILE_ITEMS),
            Map.entry("BlockId", FILE_BLOCKS),
            Map.entry("BlockTag", FILE_BLOCKS),
            Map.entry("EntityId", FILE_ENTITIES),
            Map.entry("EntityTag", FILE_ENTITIES),
            Map.entry("FluidId", FILE_FLUIDS),
            Map.entry("FluidTag", FILE_FLUIDS),
            Map.entry("MobEffectId", FILE_MOB_EFFECTS),
            Map.entry("PotionId", FILE_POTIONS),
            Map.entry("SoundId", FILE_SOUNDS),
            Map.entry("ParticleId", FILE_PARTICLES),
            Map.entry("AttributeId", FILE_ATTRIBUTES),
            Map.entry("CreativeTabId", FILE_CREATIVE_TABS),
            Map.entry("BiomeId", FILE_BIOMES),
            Map.entry("BiomeTag", FILE_BIOMES),
            Map.entry("EnchantmentId", FILE_ENCHANTMENTS),
            Map.entry("DamageTypeId", FILE_DAMAGE_TYPES),
            Map.entry("DimensionId", FILE_DIMENSIONS)
    );

    private static final Map<String, CombinedAlias> COMBINED_BY_FILE = Map.of(
            FILE_ITEMS, new CombinedAlias("ItemInput", "ItemId", "ItemTag"),
            FILE_BLOCKS, new CombinedAlias("BlockInput", "BlockId", "BlockTag"),
            FILE_ENTITIES, new CombinedAlias("EntityInput", "EntityId", "EntityTag"),
            FILE_FLUIDS, new CombinedAlias("FluidInput", "FluidId", "FluidTag"),
            FILE_BIOMES, new CombinedAlias("BiomeInput", "BiomeId", "BiomeTag")
    );

    private final Map<String, List<String>> registryIds;

    public RegistryEnumStubGenerator(@NotNull Map<String, List<String>> registryIds) {
        this.registryIds = normalizeRegistries(registryIds);
    }

    /** One generated stub file ready to be written into the workspace. */
    public record RegistryStubFile(@NotNull String fileName, @NotNull String content) {}

    private record CombinedAlias(@NotNull String name, @NotNull String idAlias, @NotNull String tagAlias) {
        @NotNull
        private String union() {
            return idAlias + " | " + tagAlias + " | string";
        }
    }

    /**
     * Normalizes a registry id to {@code namespace:path} form.
     *
     * <p>Legacy dot input such as {@code minecraft.dirt} becomes
     * {@code minecraft:dirt}; an unnamespaced id such as {@code dirt} defaults
     * to the {@code minecraft} namespace.</p>
     *
     * @param rawId raw registry id
     * @return normalized lowercase {@code namespace:path} id
     * @throws IllegalArgumentException when the id is blank or has an empty namespace/path
     */
    @NotNull
    public static String normalizeId(@NotNull String rawId) {
        String trimmed = rawId.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Registry id must not be blank");
        }
        String namespace;
        String path;
        int colon = trimmed.indexOf(':');
        if (colon >= 0) {
            namespace = trimmed.substring(0, colon);
            path = trimmed.substring(colon + 1);
        } else {
            int dot = trimmed.indexOf('.');
            if (dot > 0 && dot < trimmed.length() - 1) {
                namespace = trimmed.substring(0, dot);
                path = trimmed.substring(dot + 1);
            } else {
                namespace = DEFAULT_NAMESPACE;
                path = trimmed;
            }
        }
        namespace = namespace.trim().toLowerCase(Locale.ROOT);
        path = path.trim().toLowerCase(Locale.ROOT);
        if (namespace.isEmpty() || path.isEmpty()) {
            throw new IllegalArgumentException("Registry id must have a namespace and path: " + rawId);
        }
        return namespace + ":" + path;
    }

    /**
     * Normalizes a tag id to {@code #namespace:path} form.
     *
     * @param rawId raw tag id, with or without the leading {@code #}
     * @return normalized {@code #namespace:path} tag id
     * @throws IllegalArgumentException when the tag id is blank or has an empty namespace/path
     */
    @NotNull
    public static String normalizeTagId(@NotNull String rawId) {
        String trimmed = rawId.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Tag id must not be blank");
        }
        String withoutHash = trimmed.startsWith(TAG_PREFIX) ? trimmed.substring(1) : trimmed;
        return TAG_PREFIX + normalizeId(withoutHash);
    }

    /**
     * Renders all registry stub files grouped by registry family.
     *
     * <p>Files are returned in deterministic name order; aliases inside each file
     * are sorted. Combined input aliases are emitted after the base aliases of
     * the same file.</p>
     *
     * @return ordered list of generated stub files
     */
    @NotNull
    public List<RegistryStubFile> generateFiles() {
        Map<String, List<String>> grouped = new ConcurrentHashMap<>();
        List<String> aliases = new ArrayList<>(registryIds.keySet());
        Collections.sort(aliases);
        for (String alias : aliases) {
            String fileBase = FILE_BY_ALIAS.getOrDefault(alias, alias.toLowerCase(Locale.ROOT));
            addAliasToGroup(grouped, fileBase, alias);
        }
        List<String> fileBases = new ArrayList<>(grouped.keySet());
        Collections.sort(fileBases);
        List<RegistryStubFile> files = new ArrayList<>(fileBases.size());
        for (String fileBase : fileBases) {
            files.add(renderStubFile(fileBase, grouped.get(fileBase)));
        }
        return List.copyOf(files);
    }

    private static void addAliasToGroup(Map<String, List<String>> grouped, String fileBase, String alias) {
        List<String> groupedAliases = grouped.get(fileBase);
        if (groupedAliases == null) {
            groupedAliases = new ArrayList<>();
            grouped.put(fileBase, groupedAliases);
        }
        groupedAliases.add(alias);
    }

    private RegistryStubFile renderStubFile(String fileBase, List<String> fileAliases) {
        StringBuilder out = new StringBuilder(INITIAL_BUFFER_CAPACITY);
        out.append("---@meta\n-- Auto-generated by LuaTweaker: ")
                .append(fileBase)
                .append(" registry enums for all loaded mods.\n"
                        + "-- Regenerated on startup and /lt reload. Do not edit.\n\n");
        List<String> sortedAliases = new ArrayList<>(fileAliases);
        Collections.sort(sortedAliases);
        for (String alias : sortedAliases) {
            appendAlias(out, alias, registryIds.get(alias));
        }
        appendCombinedAlias(out, fileBase);
        return new RegistryStubFile(fileBase + ".lua", out.toString());
    }

    private void appendCombinedAlias(StringBuilder out, String fileBase) {
        CombinedAlias combined = COMBINED_BY_FILE.get(fileBase);
        if (combined == null
                || !registryIds.containsKey(combined.idAlias())
                || !registryIds.containsKey(combined.tagAlias())) {
            return;
        }
        out.append("---@alias ").append(combined.name()).append(' ')
                .append(combined.union()).append('\n');
    }

    private static void appendAlias(StringBuilder out, String alias, List<String> ids) {
        out.append("---@alias ").append(alias).append('\n');
        if (ids == null || ids.isEmpty()) {
            out.append(STRING_FALLBACK);
        } else {
            for (String id : ids) {
                out.append("---| \"").append(escapeLuaString(id)).append("\"\n");
            }
            out.append(STRING_FALLBACK);
        }
        out.append('\n');
    }

    private static Map<String, List<String>> normalizeRegistries(@NotNull Map<String, List<String>> source) {
        Map<String, List<String>> normalized = new ConcurrentHashMap<>();
        for (Map.Entry<String, List<String>> entry : source.entrySet()) {
            String alias = entry.getKey();
            if (alias == null || alias.isBlank()) {
                throw new IllegalArgumentException("Registry enum alias must not be blank");
            }
            String trimmedAlias = alias.trim();
            normalized.put(trimmedAlias, normalizeIds(trimmedAlias, entry.getValue()));
        }
        return normalized;
    }

    private static List<String> normalizeIds(String alias, List<String> rawIds) {
        boolean tagAlias = alias.endsWith(TAG_ALIAS_SUFFIX);
        Set<String> ids = new TreeSet<>();
        if (rawIds != null) {
            for (String rawId : rawIds) {
                if (rawId != null) {
                    ids.add(tagAlias ? normalizeTagId(rawId) : normalizeId(rawId));
                }
            }
        }
        return List.copyOf(ids);
    }

    private static String escapeLuaString(@NotNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

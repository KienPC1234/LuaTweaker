package com.luatweaker.core.lsp;

import com.luatweaker.core.lsp.RegistryEnumStubGenerator.RegistryStubFile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies registry enum stub generation: id/tag normalization, per-registry
 * file splitting, string fallbacks, combined input aliases, escaping and
 * deterministic ordering.
 */
class RegistryEnumStubGeneratorTest {

    private static final String DIRT_ID = "minecraft:dirt";
    private static final String DIRT_LITERAL = "---| \"" + DIRT_ID + "\"";
    private static final String STONE_ID = "minecraft:stone";
    private static final String ITEM_ALIAS = "ItemId";
    private static final String TAG_ALIAS = "ItemTag";
    private static final String BLOCK_ALIAS = "BlockId";
    private static final String FLUID_ALIAS = "FluidId";
    private static final String ITEMS_FILE = "items.lua";
    private static final String BLOCKS_FILE = "blocks.lua";
    private static final String FLUIDS_FILE = "fluids.lua";
    private static final String INGOTS_TAG = "#forge:ingots";
    private static final String LOGS_TAG = "#minecraft:logs";
    private static final String ALIAS_DECL = "---@alias " + ITEM_ALIAS;

    @Nested
    class NormalizeId {

        @Test
        void normalizeIdConvertsDotSeparatorToColon() {
            assertEquals(DIRT_ID, RegistryEnumStubGenerator.normalizeId("minecraft.dirt"),
                    "dot-separated ids must normalize to namespace:path");
        }

        @Test
        void normalizeIdDefaultsMissingNamespaceToMinecraft() {
            assertEquals(DIRT_ID, RegistryEnumStubGenerator.normalizeId("dirt"),
                    "an unnamespaced id must default to the minecraft namespace");
        }

        @Test
        void normalizeIdLowercasesAndTrimsColonId() {
            assertEquals("mymod:ruby_ore", RegistryEnumStubGenerator.normalizeId("  MyMod.Ruby_Ore  "),
                    "ids must be trimmed, lowercased, and have dots converted to colons");
        }

        @Test
        void normalizeTagIdAddsHashPrefixAndNormalizesInnerId() {
            assertEquals(INGOTS_TAG, RegistryEnumStubGenerator.normalizeTagId("Forge.Ingots"),
                    "tag ids must gain a leading # and normalize like registry ids");
        }

        @Test
        void normalizeTagIdKeepsExistingHashPrefix() {
            assertEquals(LOGS_TAG, RegistryEnumStubGenerator.normalizeTagId(LOGS_TAG),
                    "existing # prefix must not be duplicated");
        }

        @Test
        void normalizeIdRejectsBlankId() {
            assertThrows(IllegalArgumentException.class, () -> RegistryEnumStubGenerator.normalizeId("   "),
                    "a blank registry id must be rejected");
        }

        @Test
        void normalizeIdRejectsEmptyPath() {
            assertThrows(IllegalArgumentException.class, () -> RegistryEnumStubGenerator.normalizeId("minecraft:"),
                    "a registry id with an empty path must be rejected");
        }

        @Test
        void normalizeIdRejectsEmptyNamespace() {
            assertThrows(IllegalArgumentException.class, () -> RegistryEnumStubGenerator.normalizeId(":dirt"),
                    "a registry id with an empty namespace must be rejected");
        }
    }

    @Nested
    class FileSplit {

        @Test
        void generateFilesSplitsIntoPerRegistryFiles() {
            List<RegistryStubFile> files = generate(Map.of(
                    ITEM_ALIAS, List.of(DIRT_ID),
                    BLOCK_ALIAS, List.of(STONE_ID),
                    FLUID_ALIAS, List.of("minecraft:water")));
            Set<String> names = files.stream().map(RegistryStubFile::fileName).collect(Collectors.toSet());
            assertEquals(Set.of(ITEMS_FILE, BLOCKS_FILE, FLUIDS_FILE), names,
                    "registry enums must be split into separate files per registry family");
        }

        @Test
        void everyFileStartsWithMetaHeader() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS, List.of(DIRT_ID))), ITEMS_FILE);
            assertTrue(content.startsWith("---@meta\n"),
                    "each registry stub file must start with ---@meta:\n" + content);
        }

        @Test
        void itemsFileEmitsItemAliasWithLiteral() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS, List.of(DIRT_ID))), ITEMS_FILE);
            assertTrue(content.contains(ALIAS_DECL + "\n" + DIRT_LITERAL + "\n"),
                    "items.lua must contain the normalized ItemId literal:\n" + content);
        }

        @Test
        void combinedInputAliasReferencesIdsAndTags() {
            String content = contentOf(generate(Map.of(
                    ITEM_ALIAS, List.of(DIRT_ID),
                    TAG_ALIAS, List.of("forge.ingots"))), ITEMS_FILE);
            assertTrue(content.contains("---@alias ItemInput ItemId | ItemTag | string"),
                    "items.lua must emit the combined ItemInput alias:\n" + content);
        }

        @Test
        void combinedInputAliasIsOmittedWithoutTagAlias() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS, List.of(DIRT_ID))), ITEMS_FILE);
            assertFalse(content.contains("---@alias ItemInput"),
                    "ItemInput must not reference an undefined ItemTag alias:\n" + content);
        }
    }

    @Nested
    class AliasOutput {

        @Test
        void aliasEndsWithStringFallbackForDynamicStrings() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS, List.of(DIRT_ID))), ITEMS_FILE);
            assertTrue(content.contains(DIRT_LITERAL + "\n---| string\n"),
                    "each non-empty alias must end with a string fallback:\n" + content);
        }

        @Test
        void emptyRegistryEmitsOnlyStringFallback() {
            String content = contentOf(generate(Map.of("BiomeId", List.of())), "biomes.lua");
            assertTrue(content.contains("---@alias BiomeId\n---| string\n"),
                    "an empty registry must emit a plain string alias:\n" + content);
        }

        @Test
        void tagAliasNormalizesAndPrefixesValuesWithHash() {
            String content = contentOf(generate(Map.of(TAG_ALIAS, List.of("Forge.Ingots"))), ITEMS_FILE);
            assertTrue(content.contains("---@alias ItemTag\n---| \"" + INGOTS_TAG + "\"\n"),
                    "ItemTag values must be #-prefixed normalized tag ids:\n" + content);
        }

        @Test
        void generateNormalizesAndSortsLiterals() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS,
                    List.of("minecraft.stone", DIRT_ID, "Minecraft.Dirt"))), ITEMS_FILE);
            int dirtIndex = content.indexOf(DIRT_LITERAL);
            int stoneIndex = content.indexOf("---| \"" + STONE_ID + "\"");
            assertTrue(dirtIndex >= 0 && stoneIndex > dirtIndex,
                    "literals must be normalized and sorted:\n" + content);
        }

        @Test
        void generateDeduplicatesLiterals() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS,
                    List.of(DIRT_ID, "Minecraft.Dirt", "minecraft.dirt"))), ITEMS_FILE);
            assertEquals(1, countOccurrences(content, DIRT_LITERAL),
                    "duplicate ids must be emitted once");
        }

        @Test
        void generateEscapesQuotesAndBackslashesInLiterals() {
            String content = contentOf(generate(Map.of(ITEM_ALIAS,
                    List.of("minecraft:foo\"bar\\baz"))), ITEMS_FILE);
            assertTrue(content.contains("---| \"minecraft:foo\\\"bar\\\\baz\""),
                    "literal quotes and backslashes must be escaped:\n" + content);
        }

        @Test
        void generateRejectsBlankAlias() {
            Map<String, List<String>> source = Map.of("   ", List.of(DIRT_ID));
            assertThrows(IllegalArgumentException.class,
                    () -> new RegistryEnumStubGenerator(source),
                    "a blank registry alias name must be rejected");
        }
    }

    private static List<RegistryStubFile> generate(Map<String, List<String>> source) {
        return new RegistryEnumStubGenerator(source).generateFiles();
    }

    private static String contentOf(List<RegistryStubFile> files, String fileName) {
        return files.stream()
                .filter(file -> file.fileName().equals(fileName))
                .map(RegistryStubFile::content)
                .findFirst()
                .orElse("");
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int found = haystack.indexOf(needle, from);
            if (found == -1) {
                return count;
            }
            count++;
            from = found + needle.length();
        }
    }
}

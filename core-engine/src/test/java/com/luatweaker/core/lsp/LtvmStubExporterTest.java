package com.luatweaker.core.lsp;

import com.luatweaker.api.log.ILuaTweakerLog;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the LSP stub exporter writes per-registry enum files, merges
 * {@code .luarc.json} without clobbering user settings, and reports I/O or JSON
 * failures through the engine logger.
 */
class LtvmStubExporterTest {

    private static final String LUAMODS_DIR = "luamods";
    private static final String STUBS_DIR = LUAMODS_DIR + "/.luatweaker/stubs";
    private static final String API_FILE = "luatweaker-api.lua";
    private static final String LEGACY_FILE = "luatweaker-registries.lua";
    private static final String ITEMS_FILE = "items.lua";
    private static final String BLOCKS_FILE = "blocks.lua";
    private static final String LUARC_FILE = ".luarc.json";
    private static final String ITEM_ALIAS = "ItemId";
    private static final String BLOCK_ALIAS = "BlockId";
    private static final String DIRT_ID = "minecraft:dirt";
    private static final String STONE_ID = "minecraft:stone";
    private static final String LIBRARY_PATH = ".luatweaker/stubs";
    private static final String PRELOAD_KEY = "Lua.workspace.preloadFileSize";

    @Nested
    class Export {

        @Test
        void exportRegistryEnumsWritesPerRegistryFiles(@TempDir Path tempDir) throws IOException {
            exportRegistry(tempDir, Map.of(
                    ITEM_ALIAS, List.of(DIRT_ID),
                    BLOCK_ALIAS, List.of(STONE_ID)));
            Path stubDir = tempDir.resolve(STUBS_DIR);
            assertTrue(Files.exists(stubDir.resolve(ITEMS_FILE)) && Files.exists(stubDir.resolve(BLOCKS_FILE)),
                    "registry export must write separate items.lua and blocks.lua files");
        }

        @Test
        void exportRegistryEnumsWritesItemAlias(@TempDir Path tempDir) throws IOException {
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            String text = Files.readString(tempDir.resolve(STUBS_DIR).resolve(ITEMS_FILE));
            assertTrue(text.contains("---@alias " + ITEM_ALIAS + "\n---| \"" + DIRT_ID + "\"\n---| string\n"),
                    "items.lua must contain the ItemId literal and string fallback:\n" + text);
        }

        @Test
        void exportRegistryEnumsDeletesLegacyCombinedFile(@TempDir Path tempDir) throws IOException {
            Path stubDir = tempDir.resolve(STUBS_DIR);
            Files.createDirectories(stubDir);
            Path legacy = stubDir.resolve(LEGACY_FILE);
            Files.writeString(legacy, "legacy");
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            assertFalse(Files.exists(legacy), "legacy luatweaker-registries.lua must be removed");
        }

        @Test
        void exportRegistryEnumsLogsErrorWhenStubDirIsBlocked(@TempDir Path tempDir) throws IOException {
            Path luamods = tempDir.resolve(LUAMODS_DIR);
            Files.createDirectories(luamods);
            Files.writeString(luamods.resolve(".luatweaker"), "blocked");
            RecordingLog log = new RecordingLog();
            ILuaTweakerLog previous = LuaTweakerLog.get();
            LuaTweakerLog.set(log);
            try {
                LtvmStubExporter.exportRegistryEnumsToWorkspace(tempDir,
                        new RegistryEnumStubGenerator(Map.of(ITEM_ALIAS, List.of(DIRT_ID))));
            } finally {
                LuaTweakerLog.set(previous);
            }
            assertTrue(log.errors.stream().anyMatch(message -> message.contains("Failed to export registry enum stubs")),
                    "an uncreatable stub directory must be logged as an export error: " + log.errors);
        }

        @Test
        void apiStubFileStartsWithMetaAnnotation(@TempDir Path tempDir) throws IOException {
            Files.createDirectories(tempDir.resolve(LUAMODS_DIR));
            LtvmStubExporter.exportToWorkspace(tempDir, new LtvmStubGenerator());
            String apiStub = Files.readString(tempDir.resolve(STUBS_DIR).resolve(API_FILE));
            assertEquals("---@meta\n", apiStub.substring(0, 9),
                    "API stub file must start with the meta annotation");
        }

        @Test
        void exportRegistryEnumsDoesNotWriteApiStub(@TempDir Path tempDir) throws IOException {
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            assertFalse(Files.exists(tempDir.resolve(STUBS_DIR).resolve(API_FILE)),
                    "registry enum export must not create the API stub file");
        }
    }

    @Nested
    class LuaRcConfig {

        @Test
        void createsLuaRcWithStubLibrary(@TempDir Path tempDir) throws IOException {
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            String luaRc = Files.readString(tempDir.resolve(LUAMODS_DIR).resolve(LUARC_FILE));
            assertTrue(luaRc.contains(LIBRARY_PATH),
                    ".luarc.json must reference the generated stubs directory:\n" + luaRc);
        }

        @Test
        void createsLuaRcWithRaisedPreloadFileSize(@TempDir Path tempDir) throws IOException {
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            String luaRc = Files.readString(tempDir.resolve(LUAMODS_DIR).resolve(LUARC_FILE));
            assertTrue(luaRc.contains("\"" + PRELOAD_KEY + "\": 8192"),
                    ".luarc.json must raise workspace.preloadFileSize:\n" + luaRc);
        }

        @Test
        void mergesExistingLuaRcPreservingCustomSetting(@TempDir Path tempDir) throws IOException {
            Path luamods = Files.createDirectories(tempDir.resolve(LUAMODS_DIR));
            Files.writeString(luamods.resolve(LUARC_FILE), "{\"customSetting\": true}");
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            String luaRc = Files.readString(luamods.resolve(LUARC_FILE));
            assertTrue(luaRc.contains("\"customSetting\": true") && luaRc.contains(PRELOAD_KEY),
                    "existing .luarc.json settings must be preserved while adding LSP settings:\n" + luaRc);
        }

        @Test
        void preservesLargerExistingPreloadFileSize(@TempDir Path tempDir) throws IOException {
            Path luamods = Files.createDirectories(tempDir.resolve(LUAMODS_DIR));
            Files.writeString(luamods.resolve(LUARC_FILE), "{\"" + PRELOAD_KEY + "\": 16384}");
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            String luaRc = Files.readString(luamods.resolve(LUARC_FILE));
            assertTrue(luaRc.contains("16384"),
                    "an existing larger preloadFileSize must not be lowered:\n" + luaRc);
        }

        @Test
        void addsLibraryWhenMissingFromExistingConfig(@TempDir Path tempDir) throws IOException {
            Path luamods = Files.createDirectories(tempDir.resolve(LUAMODS_DIR));
            Files.writeString(luamods.resolve(LUARC_FILE), "{\"" + PRELOAD_KEY + "\": 8192}");
            exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            String luaRc = Files.readString(luamods.resolve(LUARC_FILE));
            assertTrue(luaRc.contains(LIBRARY_PATH),
                    "existing .luarc.json without the stubs library must gain it:\n" + luaRc);
        }

        @Test
        void warnsOnInvalidLuaRcJson(@TempDir Path tempDir) throws IOException {
            Path luamods = Files.createDirectories(tempDir.resolve(LUAMODS_DIR));
            Files.writeString(luamods.resolve(LUARC_FILE), "{");
            RecordingLog log = new RecordingLog();
            ILuaTweakerLog previous = LuaTweakerLog.get();
            LuaTweakerLog.set(log);
            try {
                exportRegistry(tempDir, Map.of(ITEM_ALIAS, List.of(DIRT_ID)));
            } finally {
                LuaTweakerLog.set(previous);
            }
            assertTrue(log.warnings.stream().anyMatch(message -> message.contains("Skipped .luarc.json update")),
                    "invalid .luarc.json must be reported as a warning: " + log.warnings);
        }
    }

    private static void exportRegistry(Path tempDir, Map<String, List<String>> ids) throws IOException {
        Files.createDirectories(tempDir.resolve(LUAMODS_DIR));
        LtvmStubExporter.exportRegistryEnumsToWorkspace(tempDir, new RegistryEnumStubGenerator(ids));
    }

    private static final class RecordingLog implements ILuaTweakerLog {
        private final List<String> errors = new ArrayList<>();
        private final List<String> warnings = new ArrayList<>();

        @Override
        public void info(LogStage stage, String message) {
        }

        @Override
        public void warn(LogStage stage, String message) {
            warnings.add(message);
        }

        @Override
        public void error(LogStage stage, String message) {
            errors.add(message);
        }

        @Override
        public void debug(LogStage stage, String message) {
        }

        @Override
        public void script(LogStage stage, String message, String file, int line) {
        }

        @Override
        public void recipe(LogStage stage, String recipeId, String outputItem, String details) {
        }

        @Override
        public void section(String title) {
        }
    }
}

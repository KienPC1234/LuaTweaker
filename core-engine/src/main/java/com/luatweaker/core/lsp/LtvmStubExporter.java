package com.luatweaker.core.lsp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class LtvmStubExporter {
    private static final String API_STUB_FILE = "luatweaker-api.lua";
    private static final String LEGACY_REGISTRY_STUB_FILE = "luatweaker-registries.lua";
    private static final String STUB_RELATIVE_DIR = ".luatweaker/stubs";
    private static final String STUB_LIBRARY_PATH = ".luatweaker/stubs";
    private static final String LUARC_FILE_NAME = ".luarc.json";
    private static final String SCHEMA_URL =
            "https://raw.githubusercontent.com/LuaLS/vscode-lua/master/setting/schema.json";
    private static final String LIBRARY_KEY = "Lua.workspace.library";
    private static final String PRELOAD_KEY = "Lua.workspace.preloadFileSize";
    private static final String DIAGNOSTICS_KEY = "Lua.diagnostics.globals";
    private static final int PRELOAD_FILE_SIZE_KB = 8192;
    private static final List<String> DEFAULT_GLOBALS = List.of("Mod", "mod", "game", "item", "ingredient");
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();

    private LtvmStubExporter() {
    }

    public static void exportToWorkspace(Path runDir, LtvmStubGenerator generator) {
        try {
            StubWorkspace workspace = prepareWorkspace(runDir);
            Path stubFile = workspace.stubDir().resolve(API_STUB_FILE);
            Files.writeString(stubFile, generator.getResult());
            LuaTweakerLog.get().info(LogStage.SYSTEM,
                    "[LTVM] Successfully exported LSP stubs to: " + stubFile.toAbsolutePath());
            writeLuaRcConfig(workspace.luamodsDir());
        } catch (IOException e) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "[LTVM] Failed to export LSP stubs: " + e.getMessage());
        }
    }

    public static void exportRegistryEnumsToWorkspace(Path runDir, RegistryEnumStubGenerator generator) {
        try {
            StubWorkspace workspace = prepareWorkspace(runDir);
            List<RegistryEnumStubGenerator.RegistryStubFile> files = generator.generateFiles();
            for (RegistryEnumStubGenerator.RegistryStubFile file : files) {
                Files.writeString(workspace.stubDir().resolve(file.fileName()), file.content());
            }
            Files.deleteIfExists(workspace.stubDir().resolve(LEGACY_REGISTRY_STUB_FILE));
            LuaTweakerLog.get().info(LogStage.SYSTEM,
                    "[LTVM] Exported " + files.size() + " registry enum stub files to: "
                            + workspace.stubDir().toAbsolutePath());
            writeLuaRcConfig(workspace.luamodsDir());
        } catch (IOException e) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "[LTVM] Failed to export registry enum stubs: " + e.getMessage());
        }
    }

    private record StubWorkspace(Path luamodsDir, Path stubDir) {}

    private static StubWorkspace prepareWorkspace(Path runDir) throws IOException {
        Path luamodsDir = resolveLuamodsDir(runDir);
        if (!Files.exists(luamodsDir)) {
            Files.createDirectories(luamodsDir);
        }
        Path stubDir = luamodsDir.resolve(STUB_RELATIVE_DIR);
        Files.createDirectories(stubDir);
        return new StubWorkspace(luamodsDir, stubDir);
    }

    /**
     * Prefers an existing {@code luamods} next to the run dir (dev workspace
     * layout) and falls back to {@code runDir/luamods}.
     */
    private static Path resolveLuamodsDir(Path runDir) {
        Path luamodsDir = runDir.resolve("luamods");
        if (Files.exists(luamodsDir)) {
            return luamodsDir;
        }
        Path parent = runDir.toAbsolutePath().getParent();
        if (parent == null) {
            return luamodsDir;
        }
        Path siblingLuamods = parent.resolve("luamods");
        return Files.exists(siblingLuamods) ? siblingLuamods : luamodsDir;
    }

    /**
     * Creates or merges {@code .luarc.json} so VS Code LuaLS loads the generated
     * stubs directory and does not skip large per-registry enum files.
     *
     * <p>Existing user settings are preserved; only the stubs library path and
     * the minimum preload file size are added/raised when missing.</p>
     */
    private static void writeLuaRcConfig(Path luamodsDir) throws IOException {
        Path luaRcFile = luamodsDir.resolve(LUARC_FILE_NAME);
        if (!Files.exists(luaRcFile)) {
            Files.writeString(luaRcFile, PRETTY_GSON.toJson(createDefaultLuaRc()));
            LuaTweakerLog.get().info(LogStage.SYSTEM,
                    "[LTVM] Auto-generated VS Code LSP config: " + luaRcFile.toAbsolutePath());
            return;
        }
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(Files.readString(luaRcFile));
        } catch (JsonSyntaxException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[LTVM] Skipped .luarc.json update (invalid JSON): "
                            + luaRcFile.toAbsolutePath() + " - " + e.getMessage());
            return;
        }
        if (!parsed.isJsonObject()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[LTVM] Skipped .luarc.json update (expected a JSON object): "
                            + luaRcFile.toAbsolutePath());
            return;
        }
        JsonObject root = parsed.getAsJsonObject();
        boolean changed = ensureLibraryEntry(root);
        changed |= ensurePreloadFileSize(root);
        if (changed) {
            Files.writeString(luaRcFile, PRETTY_GSON.toJson(root));
            LuaTweakerLog.get().info(LogStage.SYSTEM,
                    "[LTVM] Updated VS Code LSP config: " + luaRcFile.toAbsolutePath());
        }
    }

    private static JsonObject createDefaultLuaRc() {
        JsonObject root = new JsonObject();
        root.addProperty("$schema", SCHEMA_URL);
        JsonArray library = new JsonArray();
        library.add(STUB_LIBRARY_PATH);
        root.add(LIBRARY_KEY, library);
        root.addProperty(PRELOAD_KEY, PRELOAD_FILE_SIZE_KB);
        JsonArray globals = new JsonArray();
        for (String global : DEFAULT_GLOBALS) {
            globals.add(global);
        }
        root.add(DIAGNOSTICS_KEY, globals);
        return root;
    }

    private static boolean ensureLibraryEntry(JsonObject root) {
        JsonElement existing = root.get(LIBRARY_KEY);
        JsonArray library;
        if (existing != null && existing.isJsonArray()) {
            library = existing.getAsJsonArray();
        } else {
            library = new JsonArray();
            root.add(LIBRARY_KEY, library);
            library.add(STUB_LIBRARY_PATH);
            return true;
        }
        for (JsonElement item : library) {
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()
                    && STUB_LIBRARY_PATH.equals(item.getAsString())) {
                return false;
            }
        }
        library.add(STUB_LIBRARY_PATH);
        return true;
    }

    private static boolean ensurePreloadFileSize(JsonObject root) {
        JsonElement existing = root.get(PRELOAD_KEY);
        if (existing != null && existing.isJsonPrimitive() && existing.getAsJsonPrimitive().isNumber()
                && existing.getAsDouble() >= PRELOAD_FILE_SIZE_KB) {
            return false;
        }
        root.addProperty(PRELOAD_KEY, PRELOAD_FILE_SIZE_KB);
        return true;
    }
}

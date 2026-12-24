package com.luatweaker.common.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.luatweaker.content.ContentServiceImpl;
import com.luatweaker.content.DatapackServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** Language asset generation merges existing files and physical zip assets win over fallbacks. */
class ContentLangAndZipAssetsTest {

    private static final String LANG_KEY = "assets/mymod/lang/en_us.json";
    private static final String ITEM_MODEL_KEY = "assets/mymod/models/item/ruby_ore.json";
    private static final String BLOCKSTATE_KEY = "assets/mymod/blockstates/ruby_ore.json";
    private static final String DEFAULT_LANG_KEY = "assets/luatweaker/lang/en_us.json";
    private static final String SHARD_ID = "mymod:ruby_shard";
    private static final String ORE_ID = "mymod:ruby_ore";
    private static final String ITEM_NAME = "Ruby Shard";
    private static final String BLOCK_NAME = "Ruby Ore";
    private static final String BEAST_NAME = "Crystal Beast";

    @Test
    void generatedLanguagesArePerNamespaceAndHonorDisplayNames(@TempDir Path tempDir) throws IOException {
        ContentServiceImpl content = sampleContent();
        DatapackServiceImpl datapack = new DatapackServiceImpl();

        ContentVirtualFiles.rebuild(createLuaDir(tempDir).toFile(), content, datapack);

        JsonObject expected = new JsonObject();
        expected.addProperty("item.mymod.ruby_shard", ITEM_NAME);
        expected.addProperty("block.mymod.ruby_ore", BLOCK_NAME);
        expected.addProperty("item.mymod.ruby_ore", BLOCK_NAME);
        expected.addProperty("entity.mymod.crystal_beast", BEAST_NAME);
        expected.addProperty("item.mymod.crystal_beast_spawn_egg", BEAST_NAME + " Spawn Egg");
        assertEquals(expected,
                JsonParser.parseString(datapack.getVirtualFiles().get(LANG_KEY)).getAsJsonObject(),
                "namespaced content must generate display-name-aware entries in its own lang file");
    }

    @Test
    void namespacedContentDoesNotPolluteLuatweakerLang(@TempDir Path tempDir) throws IOException {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createItem(SHARD_ID, null);
        DatapackServiceImpl datapack = new DatapackServiceImpl();

        ContentVirtualFiles.rebuild(createLuaDir(tempDir).toFile(), content, datapack);

        assertFalse(datapack.getVirtualFiles().containsKey(DEFAULT_LANG_KEY),
                "namespaced content must not be dumped into the luatweaker language file");
    }

    @Test
    void existingVirtualLanguageEntriesWinOverGeneratedDefaults(@TempDir Path tempDir) throws IOException {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createItem(SHARD_ID, item -> item.displayName("Generated Name"));
        content.createBlock(ORE_ID, null);
        DatapackServiceImpl datapack = new DatapackServiceImpl();
        datapack.addData(LANG_KEY, "{\"item.mymod.ruby_shard\":\"Manual Name\",\"gui.custom\":\"Custom\"}");

        ContentVirtualFiles.rebuild(createLuaDir(tempDir).toFile(), content, datapack);

        JsonObject expected = new JsonObject();
        expected.addProperty("item.mymod.ruby_shard", "Manual Name");
        expected.addProperty("gui.custom", "Custom");
        expected.addProperty("block.mymod.ruby_ore", BLOCK_NAME);
        expected.addProperty("item.mymod.ruby_ore", BLOCK_NAME);
        assertEquals(expected,
                JsonParser.parseString(datapack.getVirtualFiles().get(LANG_KEY)).getAsJsonObject(),
                "existing virtual entries must win while missing generated keys are added");
    }

    @Test
    void zipLanguageIsMergedWithGeneratedKeys(@TempDir Path tempDir) throws IOException {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createItem(SHARD_ID, item -> item.displayName("Generated Name"));
        content.createBlock(ORE_ID, null);
        DatapackServiceImpl datapack = new DatapackServiceImpl();
        Path luaDir = createLuaDir(tempDir);
        writeZip(luaDir.resolve("mymod.zip"),
                LANG_KEY, "{\"item.mymod.ruby_shard\":\"Zip Name\"}");

        ContentVirtualFiles.rebuild(luaDir.toFile(), content, datapack);

        JsonObject expected = new JsonObject();
        expected.addProperty("item.mymod.ruby_shard", "Zip Name");
        expected.addProperty("block.mymod.ruby_ore", BLOCK_NAME);
        expected.addProperty("item.mymod.ruby_ore", BLOCK_NAME);
        assertEquals(expected,
                JsonParser.parseString(datapack.getVirtualFiles().get(LANG_KEY)).getAsJsonObject(),
                "language entries shipped in a zip LuaMod must win and merge with generated keys");
    }

    @Test
    void zipModelIsNotShadowedByGeneratedFallback(@TempDir Path tempDir) throws IOException {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createBlock(ORE_ID, null);
        DatapackServiceImpl datapack = new DatapackServiceImpl();
        Path luaDir = createLuaDir(tempDir);
        writeZip(luaDir.resolve("mymod.zip"),
                ITEM_MODEL_KEY, "{\"parent\":\"custom:block/ruby_ore\"}");

        ContentVirtualFiles.rebuild(luaDir.toFile(), content, datapack);

        assertNull(datapack.getVirtualFiles().get(ITEM_MODEL_KEY),
                "a model shipped in a zip LuaMod must not be shadowed by a generated fallback");
    }

    @Test
    void unshippedZipAssetsAreStillGenerated(@TempDir Path tempDir) throws IOException {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createBlock(ORE_ID, null);
        DatapackServiceImpl datapack = new DatapackServiceImpl();
        Path luaDir = createLuaDir(tempDir);
        writeZip(luaDir.resolve("mymod.zip"),
                ITEM_MODEL_KEY, "{\"parent\":\"custom:block/ruby_ore\"}");

        ContentVirtualFiles.rebuild(luaDir.toFile(), content, datapack);

        assertNotNull(datapack.getVirtualFiles().get(BLOCKSTATE_KEY),
                "assets that are not shipped physically must still be generated");
    }

    private static ContentServiceImpl sampleContent() {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createItem(SHARD_ID, item -> item.displayName(ITEM_NAME));
        content.createBlock(ORE_ID, block -> block.displayName(BLOCK_NAME));
        content.createEntity("mymod:crystal_beast", entity -> entity.spawnEgg(0xFF0000, 0x00FF00));
        return content;
    }

    private static Path createLuaDir(Path tempDir) throws IOException {
        return Files.createDirectories(tempDir.resolve("luamods"));
    }

    private static void writeZip(Path zipPath, String... entries) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            for (int i = 0; i + 1 < entries.length; i += 2) {
                writeEntry(zip, entries[i], entries[i + 1]);
            }
        }
    }

    private static void writeEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

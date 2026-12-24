package com.luatweaker.content;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runtime virtual datapack files work end to end through Lua. */
class DatapackVirtualFilesTest extends ContentFixture {

    private static final String DATAPACK_CHUNK = "datapack_chunk";
    private static final String DATAPACK_SCRIPT = """
            datapack:addJsonRecipe("custom_crafting", '{"type":"minecraft:crafting_shapeless"}')
        """;
    private static final String RECIPE_FILE = "data/luatweaker/recipe/custom_crafting.json";

    private void runDatapackScript() throws IOException {
        engine.executeScript(scriptFile(DATAPACK_SCRIPT), DATAPACK_CHUNK);
    }

    @Test
    void datapackFileCount() throws IOException {
        runDatapackScript();

        assertEquals(1, datapackService.getVirtualFiles().size(),
                "exactly one virtual file must be registered");
    }

    @Test
    void datapackFileKey() throws IOException {
        runDatapackScript();

        assertTrue(datapackService.getVirtualFiles().containsKey(RECIPE_FILE),
                "the recipe must land at its datapack path");
    }

    @Test
    void clearStartsNonEmpty() {
        datapackService.addJsonRecipe("custom_crafting", "{}");
        datapackService.addData("data/mymod/recipe/stale.json", "{}");
        datapackService.addTag("block", "minecraft:mineable/pickaxe", List.of("mymod:test_block"));

        assertFalse(datapackService.getVirtualFiles().isEmpty(),
                "the pack must be non-empty before clearing");
    }

    @Test
    void clearWipesEverything() {
        datapackService.addJsonRecipe("custom_crafting", "{}");
        datapackService.addData("data/mymod/recipe/stale.json", "{}");
        datapackService.addTag("block", "minecraft:mineable/pickaxe", List.of("mymod:test_block"));
        datapackService.clear();

        assertTrue(datapackService.getVirtualFiles().isEmpty(),
                "a reload must start from a clean virtual pack so stale files disappear");
    }
}

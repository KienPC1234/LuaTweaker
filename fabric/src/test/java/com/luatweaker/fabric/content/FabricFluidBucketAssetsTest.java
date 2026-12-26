package com.luatweaker.fabric.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.luatweaker.content.ContentServiceImpl;
import com.luatweaker.content.DatapackServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies Fabric fluid bucket two-layer generated model JSON output.
 */
class FabricFluidBucketAssetsTest {

    @Test
    void injectWritesTwoLayerGeneratedModelWithDefaultAndCustomTextures() {
        ContentServiceImpl content = new ContentServiceImpl();
        content.createFluid("liquid_crystal", null);
        content.createFluid("mymod:mana", null).stillTexture("mymod:block/mana_still");

        DatapackServiceImpl datapack = new DatapackServiceImpl();
        content.getRegisteredFluids().forEach(fluid -> FabricFluidBucketAssets.injectBucketAsset(datapack, fluid));

        JsonObject crystalModel = JsonParser.parseString(
                datapack.getVirtualFiles().get("assets/luatweaker/models/item/liquid_crystal_bucket.json"))
                .getAsJsonObject();
        JsonObject manaModel = JsonParser.parseString(
                datapack.getVirtualFiles().get("assets/mymod/models/item/mana_bucket.json"))
                .getAsJsonObject();

        assertEquals(
                List.of(
                        "minecraft:item/generated",
                        "minecraft:item/bucket",
                        "minecraft:block/water_still",
                        "mymod:block/mana_still"),
                List.of(
                        crystalModel.get("parent").getAsString(),
                        crystalModel.getAsJsonObject("textures").get("layer0").getAsString(),
                        crystalModel.getAsJsonObject("textures").get("layer1").getAsString(),
                        manaModel.getAsJsonObject("textures").get("layer1").getAsString()),
                "Fabric bucket models must use minecraft:item/generated with bucket layer0 and resolved still layer1");
    }
}

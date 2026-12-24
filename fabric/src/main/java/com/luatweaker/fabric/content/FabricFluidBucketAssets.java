package com.luatweaker.fabric.content;

import com.luatweaker.api.content.IContentService;
import com.luatweaker.api.content.IDatapackService;
import com.luatweaker.api.content.IFluidBuilder;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.common.util.CallbackFirewall;
import org.jetbrains.annotations.NotNull;

/**
 * Fabric fluid bucket item models.
 *
 * <p>Vanilla item models cannot reference a fluid directly; a two-layer generated model
 * (bucket + still texture on layer1, tinted by the item color handler registered in
 * {@code FluidClientVisuals}) is the Fabric equivalent of NeoForge's fluid_container model.</p>
 */
public final class FabricFluidBucketAssets {

    private static final String DEFAULT_STILL_TEXTURE = "minecraft:block/water_still";

    private FabricFluidBucketAssets() {
    }

    public static void inject(@NotNull IDatapackService datapackService,
                              @NotNull IContentService contentService) {
        for (IFluidBuilder builder : contentService.getRegisteredFluids()) {
            CallbackFirewall.run(() -> injectBucketAsset(datapackService, builder), LogStage.SYSTEM,
                    () -> "[FabricFluidBucketAssets] Failed bucket asset for '" + builder.getId() + "'");
        }
    }

    private static void injectBucketAsset(@NotNull IDatapackService datapackService,
                                          @NotNull IFluidBuilder builder) {
        String[] parts = parseId(builder.getId());
        String namespace = parts[0];
        String id = parts[1];
        String bucketId = id + "_bucket";
        String still = builder.getStillTexture() != null ? builder.getStillTexture() : DEFAULT_STILL_TEXTURE;
        String bucketJson = "{\n"
                + "  \"parent\": \"minecraft:item/generated\",\n"
                + "  \"textures\": {\n"
                + "    \"layer0\": \"minecraft:item/bucket\",\n"
                + "    \"layer1\": \"" + still + "\"\n"
                + "  }\n"
                + "}";
        String bucketKey = "assets/" + namespace + "/models/item/" + bucketId + ".json";
        datapackService.addData(bucketKey, bucketJson);
    }

    private static String[] parseId(String id) {
        if (id != null && id.contains(":")) {
            return id.split(":", 2);
        }
        return new String[]{"luatweaker", id != null ? id : "unknown"};
    }
}

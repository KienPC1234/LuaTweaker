package com.luatweaker.common.content;

import com.luatweaker.content.DatapackServiceImpl;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The virtual resource pack serves text and binary virtual assets and indexes namespaces. */
class VirtualPackBinaryServingTest {

    private static final String NAMESPACE = "mymod";
    private static final String TEXTURE_KEY = "assets/" + NAMESPACE + "/textures/block/ruby.png";
    private static final String MODEL_KEY = "assets/" + NAMESPACE + "/models/item/ruby.json";
    private static final String MODEL_JSON = "{\"parent\":\"minecraft:item/generated\"}";
    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    @Test
    void virtualPackServesExactBinaryBytes(@TempDir Path tempDir) throws IOException {
        DatapackServiceImpl datapack = datapackWithAssets();
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(NAMESPACE,
                "textures/block/ruby.png");
        try (LuaTweakerVirtualPackResources pack = createPack(tempDir, datapack);
                InputStream stream = openRequired(pack, texture)) {
            assertArrayEquals(PNG_BYTES, stream.readAllBytes(),
                    "virtual pack must stream the exact raw bytes of binary assets");
        }
    }

    @Test
    void virtualPackServesTextAsUtf8(@TempDir Path tempDir) throws IOException {
        DatapackServiceImpl datapack = datapackWithAssets();
        ResourceLocation model = ResourceLocation.fromNamespaceAndPath(NAMESPACE,
                "models/item/ruby.json");
        try (LuaTweakerVirtualPackResources pack = createPack(tempDir, datapack);
                InputStream stream = openRequired(pack, model)) {
            assertEquals(MODEL_JSON, new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                    "text assets must be UTF-8 encoded");
        }
    }

    @Test
    void virtualPackDiscoversBinaryNamespaces(@TempDir Path tempDir) throws IOException {
        DatapackServiceImpl datapack = datapackWithAssets();
        try (LuaTweakerVirtualPackResources pack = createPack(tempDir, datapack)) {
            assertEquals(Set.of(NAMESPACE), pack.getNamespaces(PackType.CLIENT_RESOURCES),
                    "binary-only namespaces must be discovered by the virtual pack");
        }
    }

    @Test
    void virtualPackListsBinaryResources(@TempDir Path tempDir) throws IOException {
        DatapackServiceImpl datapack = datapackWithAssets();
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(NAMESPACE,
                "textures/block/ruby.png");
        try (LuaTweakerVirtualPackResources pack = createPack(tempDir, datapack)) {
            List<ResourceLocation> listed = new ArrayList<>();
            pack.listResources(PackType.CLIENT_RESOURCES, NAMESPACE, "textures",
                    (rl, supplier) -> listed.add(rl));
            assertTrue(listed.contains(texture),
                    "binary virtual assets must appear in listResources");
        }
    }

    private static DatapackServiceImpl datapackWithAssets() {
        DatapackServiceImpl datapack = new DatapackServiceImpl();
        datapack.addBinaryData(TEXTURE_KEY, PNG_BYTES);
        datapack.addData(MODEL_KEY, MODEL_JSON);
        return datapack;
    }

    private static LuaTweakerVirtualPackResources createPack(Path tempDir, DatapackServiceImpl datapack) {
        PackLocationInfo location = new PackLocationInfo("test_pack", Component.literal("Test"),
                PackSource.BUILT_IN, Optional.empty());
        return new LuaTweakerVirtualPackResources(location, PackType.CLIENT_RESOURCES,
                tempDir.toFile(), datapack);
    }

    private static InputStream openRequired(LuaTweakerVirtualPackResources pack,
                                           ResourceLocation location) throws IOException {
        IoSupplier<InputStream> supplier = pack.getResource(PackType.CLIENT_RESOURCES, location);
        assertNotNull(supplier, "virtual asset must be served: " + location);
        return supplier.get();
    }
}

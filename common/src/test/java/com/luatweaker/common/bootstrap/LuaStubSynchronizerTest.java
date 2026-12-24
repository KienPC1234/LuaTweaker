package com.luatweaker.common.bootstrap;

import com.luatweaker.api.pal.IPlatformRegistries;
import com.luatweaker.api.pal.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies stub export writes registry enum aliases when a registry platform is
 * installed and degrades to API-only stubs when no registry bridge exists.
 */
class LuaStubSynchronizerTest {

    private static final String STUBS_DIR = "luamods/.luatweaker/stubs";
    private static final String API_FILE = "luatweaker-api.lua";
    private static final String ENUM_FILE = "items.lua";
    private static final String DIRT_LITERAL = "---| \"minecraft:dirt\"";

    @Test
    void exportWritesRegistryEnumFileWhenPlatformProvidesRegistries(@TempDir Path tempDir) {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        Platform.setRegistries(new IPlatformRegistries() {
            @Override
            public Map<String, List<String>> snapshotRegistryIds() {
                return Map.of("ItemId", List.of("minecraft.dirt"));
            }
        });
        try {
            LuaStubSynchronizer.exportIfEnabled(tempDir.toFile());
        } finally {
            Platform.setRegistries(previous);
        }

        Path enumStub = tempDir.resolve(STUBS_DIR).resolve(ENUM_FILE);
        assertTrue(Files.exists(enumStub), "registry enum stub file must be exported");
    }

    @Test
    void exportedRegistryEnumContainsNormalizedDirtId(@TempDir Path tempDir) throws IOException {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        Platform.setRegistries(new IPlatformRegistries() {
            @Override
            public Map<String, List<String>> snapshotRegistryIds() {
                return Map.of("ItemId", List.of("minecraft.dirt"));
            }
        });
        try {
            LuaStubSynchronizer.exportIfEnabled(tempDir.toFile());
        } finally {
            Platform.setRegistries(previous);
        }

        Path enumStub = tempDir.resolve(STUBS_DIR).resolve(ENUM_FILE);
        assertTrue(Files.readString(enumStub).contains(DIRT_LITERAL),
                "exported enum stub must contain the normalized dirt id");
    }

    @Test
    void exportWritesApiStubEvenWithoutRegistryBridge(@TempDir Path tempDir) {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        Platform.setRegistries(null);
        try {
            LuaStubSynchronizer.exportIfEnabled(tempDir.toFile());
        } finally {
            Platform.setRegistries(previous);
        }

        Path apiStub = tempDir.resolve(STUBS_DIR).resolve(API_FILE);
        assertTrue(Files.exists(apiStub), "API stub file must still be exported");
    }

    @Test
    void exportSkipsRegistryEnumFileWhenPlatformHasNoRegistries(@TempDir Path tempDir) {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        Platform.setRegistries(null);
        try {
            LuaStubSynchronizer.exportIfEnabled(tempDir.toFile());
        } finally {
            Platform.setRegistries(previous);
        }

        Path enumStub = tempDir.resolve(STUBS_DIR).resolve(ENUM_FILE);
        assertFalse(Files.exists(enumStub), "registry enum stub must be skipped without a registry bridge");
    }
}

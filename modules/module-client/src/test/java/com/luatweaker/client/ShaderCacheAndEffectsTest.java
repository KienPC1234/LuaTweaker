package com.luatweaker.client;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies real disk cache artifact reuse, flash cancellation, and headless safety of new effect APIs.
 */
class ShaderCacheAndEffectsTest extends ShaderTestFixture {

    private static final String CACHED_ID = "cached_pass";
    private static final String SENTINEL = "// disk-cache-hit-sentinel";

    @Test
    void publishPassReusesCachedArtifactsFromDiskOnHit() throws Exception {
        service.registerGlslPass(CACHED_ID, BODY);
        File[] fshFiles = cacheDir.listFiles((dir, name) -> name.endsWith(".fsh"));
        if (fshFiles == null || fshFiles.length != 1) {
            throw new AssertionError("expected exactly one persisted .fsh artifact in cacheDir");
        }
        String original = Files.readString(fshFiles[0].toPath(), StandardCharsets.UTF_8);
        Files.writeString(fshFiles[0].toPath(), original + SENTINEL + "\n", StandardCharsets.UTF_8);

        FakeDatapack reloadedDatapack = new FakeDatapack();
        ShaderServiceImpl reloadedService = new ShaderServiceImpl(reloadedDatapack, cacheDir);
        reloadedService.registerGlslPass(CACHED_ID, BODY);
        String republished = reloadedDatapack.getVirtualFiles()
                .get("assets/luatweaker/shaders/program/lt_" + CACHED_ID + ".fsh");
        assertTrue(republished != null && republished.contains(SENTINEL),
                "cache hit must load the persisted fragment artifact from disk instead of regenerating");
    }

    @Test
    void stopFlashClearsActiveFlashImmediately() {
        long start = 1_000_000_000L;
        ClientScreenFlash.startAt("#FF0000", 5.0, start);
        ClientScreenFlash.stop();
        assertEquals(0, ClientScreenFlash.colorAt(start + 100L),
                "ClientScreenFlash.stop must immediately clear an active flash");
    }

    @Test
    void newClientEffectMethodsAreSafeWithoutPlatformClient() {
        ClientEffectsServiceImpl effects = new ClientEffectsServiceImpl();
        assertDoesNotThrow(() -> {
            effects.spawnParticles("flame", 0.0, 64.0, 0.0, 5, 0.5, 0.5, 0.5, 0.1, false);
            effects.spawnParticleOptions("dust", 0.0, 64.0, 0.0, 0.0, 0.0, 0.0, null, false);
        }, "new ClientEffects methods must no-op cleanly when no platform client is bound");
    }

    @Test
    void cacheWritesAllThreeArtifactFilesAlongsideMarker() {
        service.registerGlslPass(CACHED_ID, BODY);
        List<String> suffixes = List.of(".json", ".chain.txt", ".program.txt", ".fsh");
        List<Boolean> present = suffixes.stream()
                .map(suffix -> {
                    File[] found = cacheDir.listFiles((dir, name) -> name.endsWith(suffix));
                    return found != null && found.length == 1;
                })
                .toList();
        assertEquals(List.of(true, true, true, true), present,
                "real disk cache must persist marker json, chain, program, and fragment files");
    }
}

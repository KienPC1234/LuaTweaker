package com.luatweaker.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Pins camera-delta purity, camera-shake frame caching, 2D blur kernel, and multi-pass stacking.
 */
class ShaderImprovementsTest extends ShaderTestFixture {

    private static final String EFFECT_KICK = "kick";
    private static final String PASS_A = "pass_a";
    private static final String PASS_B = "pass_b";
    private static final long EXPIRED_OFFSET_MS = 60_000L;

    @Test
    void peekCameraDeltaDoesNotExpireStateOnRead() {
        service.setEffect(EFFECT_KICK, null);
        long now = System.currentTimeMillis();
        ShaderServiceImpl.peekCameraDelta(now + EXPIRED_OFFSET_MS);
        assertNotNull(ShaderServiceImpl.peekCameraDelta(now),
                "peekCameraDelta must not clear state when queried past expiry");
    }

    @Test
    void peekCameraDeltaReturnsConsistentValuesWithinSameFrame() {
        service.setEffect(EFFECT_KICK, null);
        long now = System.currentTimeMillis();
        float[] first = ShaderServiceImpl.peekCameraDelta(now);
        float[] second = ShaderServiceImpl.peekCameraDelta(now);
        assertEquals(
                List.of(first != null, second != null, first != null && second != null && first[0] == second[0]),
                List.of(true, true, true),
                "repeated peekCameraDelta calls at the same timestamp must return identical yaw offsets");
    }

    @Test
    void builtinBlurSamplesBothAxes() {
        service.setEffect("blur", null);
        String fragment = fragmentSource("builtin_blur");
        assertEquals(List.of(true, true),
                List.of(fragment != null && fragment.contains("px.x"),
                        fragment != null && fragment.contains("px.y")),
                "builtin_blur must sample along both X and Y axes");
    }

    @Test
    void pushPassStacksAndMovesDuplicatesToTop() {
        service.registerGlslPass(PASS_A, BODY);
        service.registerGlslPass(PASS_B, BODY);
        service.activatePass(PASS_A);
        service.pushPass(PASS_B);
        service.pushPass(PASS_A);
        assertEquals(List.of(PASS_B, PASS_A), service.getActivePasses(),
                "pushing an already-active pass must move it to the top of the stack");
    }

    @Test
    void removePassDropsOnlyTargetAndUpdatesActiveTop() {
        service.registerGlslPass(PASS_A, BODY);
        service.registerGlslPass(PASS_B, BODY);
        service.activatePass(PASS_A);
        service.pushPass(PASS_B);
        service.removePass(PASS_B);
        assertEquals(List.of(PASS_A), service.getActivePasses(),
                "removing one stacked pass must keep remaining passes in order");
    }

    @Test
    void spirvRemapsSingleCustomSamplerToDiffuseSampler() {
        String source = "uniform sampler2D uTex;\nvoid main() { fragColor = texture(uTex, texCoord); }\n";
        String remapped = SpirvTranslator.remapPrimarySampler(source);
        assertEquals(
                List.of(remapped.contains("uniform sampler2D DiffuseSampler;"),
                        remapped.contains("texture(DiffuseSampler, texCoord)"),
                        !remapped.contains("uTex")),
                List.of(true, true, true),
                "a single non-standard sampler2D must be remapped to DiffuseSampler");
    }

    @Test
    void cameraShakeReturnsFrameConsistentSample() {
        CameraServiceImpl camera = new CameraServiceImpl();
        camera.shake(1.0, 2.0);
        long now = System.nanoTime();
        float[] first = CameraServiceImpl.getCameraShakeOffsets(now);
        float[] second = CameraServiceImpl.getCameraShakeOffsets(now);
        camera.stop();
        assertEquals(
                List.of(first != null, second != null,
                        first != null && second != null && first[0] == second[0] && first[2] == second[2]),
                List.of(true, true, true),
                "camera shake offsets must stay consistent across yaw/pitch and roll reads in the same frame");
    }

    @Test
    void generatedProgramJsonUsesOpaqueOverwriteBlend() {
        String json = ShaderServiceImpl.buildProgramJson(PASS_A, false, false, false, List.of());
        assertEquals(
                List.of(json.contains("\"srcrgb\": \"one\""), json.contains("\"dstrgb\": \"zero\"")),
                List.of(true, true),
                "post-processing program JSON must overwrite the swap target without redundant alpha blending");
    }

    @Test
    void builtinPassesReuseCenterTapAndGuardScreenSize() {
        service.setEffect("radialBlur", null);
        service.setEffect("chromaticAberration", null);
        service.setEffect("wobble", null);
        String radial = fragmentSource("builtin_radialblur");
        String chromatic = fragmentSource("builtin_chromatic");
        String wobble = fragmentSource("builtin_wobble");
        assertEquals(
                List.of(true, true, true, true),
                List.of(radial != null && radial.contains("for (int i = 1; i < 8; i++)"),
                        radial != null && radial.contains("vec3 c = base.rgb;"),
                        chromatic != null && chromatic.contains("max(ScreenSize, vec2(1.0))"),
                        wobble != null && wobble.contains("max(ScreenSize, vec2(1.0))")),
                "radialBlur must reuse the center sample and chromatic/wobble must guard ScreenSize");
    }
}

package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.mixin.PostChainAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.AbstractUniform;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import org.jetbrains.annotations.NotNull;

/**
 * Uploads engine globals ({@code ScreenSize}, {@code Time}) and batched user
 * uniforms to a {@link PostChain}, and restores GL state after processing so
 * HUD and Dear ImGui render cleanly on top.
 */
final class ShaderUniformUploader {

    private static final long ORIGIN_NANOS = System.nanoTime();
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private ShaderUniformUploader() {}

    static void uploadAll(@NotNull PostChain chain, @NotNull Map<String, float[]> uniforms) {
        Window window = Minecraft.getInstance().getWindow();
        float width = window != null ? Math.max(1.0f, (float) window.getWidth()) : 1.0f;
        float height = window != null ? Math.max(1.0f, (float) window.getHeight()) : 1.0f;
        float elapsedSeconds = (float) ((System.nanoTime() - ORIGIN_NANOS) / NANOS_PER_SECOND);
        ((PostChainAccessor) chain).getPasses()
                .forEach(pass -> uploadToEffect(pass.getEffect(), width, height, elapsedSeconds, uniforms));
    }

    static void restoreGlState(@NotNull RenderTarget mainTarget) {
        mainTarget.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static void uploadToEffect(EffectInstance effect, float width, float height,
                                       float elapsedSeconds, Map<String, float[]> uniforms) {
        effect.safeGetUniform("ScreenSize").set(width, height);
        effect.safeGetUniform("Time").set(elapsedSeconds);
        for (Map.Entry<String, float[]> entry : uniforms.entrySet()) {
            writeUniform(effect, entry.getKey(), entry.getValue());
        }
    }

    private static void writeUniform(EffectInstance effect, String name, float... values) {
        AbstractUniform uniform = effect.safeGetUniform(name);
        try {
            switch (values.length) {
                case 1 -> uniform.set(values[0]);
                case 2 -> uniform.set(values[0], values[1]);
                case 3 -> uniform.set(values[0], values[1], values[2]);
                case 4 -> uniform.set(values[0], values[1], values[2], values[3]);
                default -> uniform.set(values);
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Shaders] uniform '" + name + "' upload failed: " + e.getMessage());
        }
    }
}

package com.luatweaker.common.client;

import com.google.gson.JsonSyntaxException;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import java.io.IOException;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Owns one {@link PostChain} inside the Lua post-processing stack, handling
 * lazy creation on the render thread, resize tracking, uniform upload, and
 * clean disposal.
 */
final class OwnedPostChainEntry {

    private final String locationText;
    private final ResourceLocation location;
    private @Nullable PostChain chain;
    private int width = -1;
    private int height = -1;
    private boolean failed;
    private boolean closed;

    OwnedPostChainEntry(@NotNull String locationText, @NotNull ResourceLocation location) {
        this.locationText = locationText;
        this.location = location;
    }

    @NotNull String getLocationText() {
        return locationText;
    }

    boolean matches(@NotNull String name) {
        return locationText.equals(name);
    }

    void process(@NotNull Minecraft mc, @NotNull RenderTarget mainTarget,
                 @NotNull Map<String, float[]> uniforms, float partialTick) {
        if (closed || !ensureLoaded(mc, mainTarget)) {
            return;
        }
        ensureSized(mc.getWindow());
        if (chain != null) {
            ShaderUniformUploader.uploadAll(chain, uniforms);
            chain.process(partialTick);
        }
    }

    void close() {
        if (!closed && chain != null) {
            chain.close();
        }
        closed = true;
        width = -1;
        height = -1;
    }

    private boolean ensureLoaded(Minecraft mc, RenderTarget mainTarget) {
        if (chain != null) {
            return true;
        }
        if (failed || mc.getTextureManager() == null || mc.getResourceManager() == null) {
            return false;
        }
        try {
            Window window = mc.getWindow();
            int targetWidth = window != null ? Math.max(1, window.getWidth()) : 1;
            int targetHeight = window != null ? Math.max(1, window.getHeight()) : 1;
            chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mainTarget, location);
            chain.resize(targetWidth, targetHeight);
            width = targetWidth;
            height = targetHeight;
            LuaTweakerLog.get().debug(LogStage.SYSTEM, "[Shaders] owned pass '" + locationText + "' is live.");
            return true;
        } catch (IOException | JsonSyntaxException | IllegalStateException e) {
            close();
            failed = true;
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Shaders] pass '" + locationText + "' failed to load: " + e.getMessage());
            return false;
        }
    }

    private void ensureSized(@Nullable Window window) {
        if (window == null || chain == null) {
            return;
        }
        int nextWidth = Math.max(1, window.getWidth());
        int nextHeight = Math.max(1, window.getHeight());
        if (nextWidth != width || nextHeight != height) {
            chain.resize(nextWidth, nextHeight);
            width = nextWidth;
            height = nextHeight;
        }
    }
}

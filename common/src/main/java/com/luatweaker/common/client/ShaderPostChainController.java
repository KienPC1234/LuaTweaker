package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Owns an ordered stack of {@link OwnedPostChainEntry} instances instead of
 * hijacking {@code GameRenderer#currentEffect()}.
 *
 * <p>Executes after world rendering (and Iris's composite pass) and restores
 * GL state once after the stack completes so HUD and Dear ImGui render cleanly
 * on top. Uniform writes are batched in memory.</p>
 */
final class ShaderPostChainController {

    private final List<OwnedPostChainEntry> stack = new CopyOnWriteArrayList<>();
    private final Map<String, float[]> activeUniforms = new ConcurrentHashMap<>();

    void activate(@NotNull String chainLocation) {
        ResourceLocation location = parseLocation(chainLocation);
        if (location == null) {
            return;
        }
        activeUniforms.clear();
        OwnedPostChainEntry entry = new OwnedPostChainEntry(chainLocation, location);
        Minecraft.getInstance().execute(() -> {
            closeAll();
            stack.add(entry);
        });
    }

    void push(@NotNull String chainLocation) {
        ResourceLocation location = parseLocation(chainLocation);
        if (location == null) {
            return;
        }
        Minecraft.getInstance().execute(() -> {
            removeMatching(chainLocation);
            stack.add(new OwnedPostChainEntry(chainLocation, location));
        });
    }

    void remove(@NotNull String chainLocation) {
        Minecraft.getInstance().execute(() -> removeMatching(chainLocation));
    }

    void deactivate() {
        activeUniforms.clear();
        Minecraft.getInstance().execute(this::closeAll);
    }

    void setFloat(@Nullable String uniformName, float value) {
        if (uniformName != null && !uniformName.isBlank()) {
            activeUniforms.put(uniformName, new float[] { value });
        }
    }

    void setFloatVec(@Nullable String uniformName, float @Nullable ... values) {
        if (uniformName != null && !uniformName.isBlank() && values != null) {
            activeUniforms.put(uniformName, values.clone());
        }
    }

    void processActiveChain(float partialTick) {
        if (stack.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget mainTarget = mc.getMainRenderTarget();
        if (mainTarget == null) {
            return;
        }
        try {
            for (OwnedPostChainEntry entry : stack) {
                entry.process(mc, mainTarget, activeUniforms, partialTick);
            }
        } finally {
            ShaderUniformUploader.restoreGlState(mainTarget);
        }
    }

    void prepareChain(@Nullable PostChain chain) {
        if (chain == null || stack.isEmpty()) {
            return;
        }
        String name = chain.getName();
        for (OwnedPostChainEntry entry : stack) {
            if (entry.matches(name)) {
                ShaderUniformUploader.uploadAll(chain, activeUniforms);
                return;
            }
        }
    }

    private void removeMatching(String chainLocation) {
        for (OwnedPostChainEntry entry : stack) {
            if (entry.matches(chainLocation)) {
                stack.remove(entry);
                entry.close();
            }
        }
    }

    private void closeAll() {
        for (OwnedPostChainEntry entry : stack) {
            entry.close();
        }
        stack.clear();
    }

    private static @Nullable ResourceLocation parseLocation(String chainLocation) {
        ResourceLocation location = ResourceLocation.tryParse(chainLocation);
        if (location == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Shaders] refusing to load malformed chain location '" + chainLocation + "'.");
        }
        return location;
    }
}

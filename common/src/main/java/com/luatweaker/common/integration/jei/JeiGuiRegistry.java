package com.luatweaker.common.integration.jei;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Stores JEI GUI integration specs (exclusion areas and clickable recipe areas)
 * so {@code common} stays completely free of JEI API imports.
 */
public final class JeiGuiRegistry {

    public record JeiExtraAreaSpec(String key, int x, int y, int width, int height) {}

    public record JeiClickAreaSpec(
            String screenClass,
            int x,
            int y,
            int width,
            int height,
            List<ResourceLocation> categoryUids
    ) {}

    private static final ReentrantLock LOCK = new ReentrantLock();
    private static final Map<String, JeiExtraAreaSpec> EXTRA_AREAS = new ConcurrentHashMap<>();
    private static final List<JeiClickAreaSpec> CLICK_AREAS = new ArrayList<>();

    private JeiGuiRegistry() {
    }

    public static void setExtraArea(@NotNull String key, int x, int y, int width, int height) {
        if (key.isBlank() || width <= 0 || height <= 0) {
            return;
        }
        EXTRA_AREAS.put(key, new JeiExtraAreaSpec(key, x, y, width, height));
    }

    public static void removeExtraArea(@NotNull String key) {
        EXTRA_AREAS.remove(key);
    }

    public static Collection<JeiExtraAreaSpec> getExtraAreas() {
        return List.copyOf(EXTRA_AREAS.values());
    }

    public static void addClickArea(@NotNull String screenClass, int x, int y, int width, int height,
                                    @NotNull List<String> categoryIds) {
        if (screenClass.isBlank() || width <= 0 || height <= 0 || categoryIds.isEmpty()) {
            return;
        }
        List<ResourceLocation> uids = new ArrayList<>();
        for (String id : categoryIds) {
            if (id != null && !id.isBlank()) {
                uids.add(JeiSpecParser.resolveUid(id));
            }
        }
        if (uids.isEmpty()) {
            return;
        }
        LOCK.lock();
        try {
            CLICK_AREAS.add(new JeiClickAreaSpec(screenClass, x, y, width, height, List.copyOf(uids)));
        } finally {
            LOCK.unlock();
        }
    }

    public static List<JeiClickAreaSpec> getClickAreasForScreen(@NotNull String screenClass) {
        LOCK.lock();
        try {
            List<JeiClickAreaSpec> matches = new ArrayList<>();
            for (JeiClickAreaSpec area : CLICK_AREAS) {
                if (area.screenClass().equals(screenClass) || "*".equals(area.screenClass())) {
                    matches.add(area);
                }
            }
            return matches;
        } finally {
            LOCK.unlock();
        }
    }

    public static void clear() {
        EXTRA_AREAS.clear();
        LOCK.lock();
        try {
            CLICK_AREAS.clear();
        } finally {
            LOCK.unlock();
        }
        JeiRuntimeBridge.clearHiddenItems();
    }
}

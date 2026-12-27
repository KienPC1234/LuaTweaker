package com.luatweaker.common.integration.jei;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Holds hidden JEI items and the optional loader-provided runtime bridge so
 * {@code common} never imports JEI API types directly.
 */
public final class JeiRuntimeBridge {

    /** Implemented by the loader JEI plugin once {@code IJeiRuntime} is available. */
    public interface Bridge {
        boolean showCategories(@NotNull List<ResourceLocation> categoryUids);

        void setFilterText(@NotNull String filterText);

        @NotNull
        String getFilterText();

        void applyItemVisibility(@NotNull ResourceLocation itemId, boolean hidden);
    }

    private static final ReentrantLock LOCK = new ReentrantLock();
    private static final Set<ResourceLocation> HIDDEN_ITEMS = new LinkedHashSet<>();
    private static final AtomicReference<@Nullable Bridge> BRIDGE = new AtomicReference<>();

    private JeiRuntimeBridge() {
    }

    public static void setBridge(@Nullable Bridge bridge) {
        BRIDGE.set(bridge);
    }

    public static void hideItem(@NotNull String itemId) {
        if (itemId.isBlank()) {
            return;
        }
        ResourceLocation uid = JeiSpecParser.resolveUid(itemId);
        LOCK.lock();
        try {
            HIDDEN_ITEMS.add(uid);
        } finally {
            LOCK.unlock();
        }
        Bridge bridge = BRIDGE.get();
        if (bridge != null) {
            bridge.applyItemVisibility(uid, true);
        }
    }

    public static void unhideItem(@NotNull String itemId) {
        if (itemId.isBlank()) {
            return;
        }
        ResourceLocation uid = JeiSpecParser.resolveUid(itemId);
        LOCK.lock();
        try {
            HIDDEN_ITEMS.remove(uid);
        } finally {
            LOCK.unlock();
        }
        Bridge bridge = BRIDGE.get();
        if (bridge != null) {
            bridge.applyItemVisibility(uid, false);
        }
    }

    public static Set<ResourceLocation> getHiddenItems() {
        LOCK.lock();
        try {
            return Set.copyOf(HIDDEN_ITEMS);
        } finally {
            LOCK.unlock();
        }
    }

    public static boolean showCategories(@NotNull List<String> categoryIds) {
        Bridge bridge = BRIDGE.get();
        if (bridge == null || categoryIds.isEmpty()) {
            return false;
        }
        List<ResourceLocation> uids = new ArrayList<>();
        for (String id : categoryIds) {
            if (id != null && !id.isBlank()) {
                uids.add(JeiSpecParser.resolveUid(id));
            }
        }
        return !uids.isEmpty() && bridge.showCategories(uids);
    }

    public static void setFilterText(@NotNull String filterText) {
        Bridge bridge = BRIDGE.get();
        if (bridge != null) {
            bridge.setFilterText(filterText);
        }
    }

    @NotNull
    public static String getFilterText() {
        Bridge bridge = BRIDGE.get();
        return bridge == null ? "" : bridge.getFilterText();
    }

    public static void clearHiddenItems() {
        LOCK.lock();
        try {
            HIDDEN_ITEMS.clear();
        } finally {
            LOCK.unlock();
        }
    }
}

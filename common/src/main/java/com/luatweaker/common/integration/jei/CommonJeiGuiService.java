package com.luatweaker.common.integration.jei;

import com.luatweaker.integration.jei.IJeiGuiService;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Default {@link IJeiGuiService} backed by {@link JeiGuiRegistry} and
 * {@link JeiRuntimeBridge}.
 */
public final class CommonJeiGuiService implements IJeiGuiService {

    public static final String SERVICE_KEY = "JeiGuiService";

    @Override
    public void setJeiExtraArea(@NotNull String key, int x, int y, int width, int height) {
        JeiGuiRegistry.setExtraArea(key, x, y, width, height);
    }

    @Override
    public void removeJeiExtraArea(@NotNull String key) {
        JeiGuiRegistry.removeExtraArea(key);
    }

    @Override
    public void addJeiClickArea(@NotNull String screenClass, int x, int y, int width, int height,
                                @NotNull List<String> categoryIds) {
        JeiGuiRegistry.addClickArea(screenClass, x, y, width, height, categoryIds);
    }

    @Override
    public void hideJeiItem(@NotNull String itemId) {
        JeiRuntimeBridge.hideItem(itemId);
    }

    @Override
    public void unhideJeiItem(@NotNull String itemId) {
        JeiRuntimeBridge.unhideItem(itemId);
    }

    @Override
    public boolean showJeiCategories(@NotNull List<String> categoryIds) {
        return JeiRuntimeBridge.showCategories(categoryIds);
    }

    @Override
    public void setJeiFilterText(@NotNull String filterText) {
        JeiRuntimeBridge.setFilterText(filterText);
    }

    @Override
    public @NotNull String getJeiFilterText() {
        return JeiRuntimeBridge.getFilterText();
    }
}

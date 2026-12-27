package com.luatweaker.integration.jei;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Segregated JEI GUI exclusion, click area, visibility, and runtime query contract.
 * Registered separately from {@link IJeiRecipeService} so recipe managers stay small.
 */
public interface IJeiGuiService {

    /** Declares a screen rectangle that JEI should keep clear (e.g. an ImGui side panel). */
    void setJeiExtraArea(@NotNull String key, int x, int y, int width, int height);

    /** Removes a previously declared JEI exclusion rectangle. */
    void removeJeiExtraArea(@NotNull String key);

    /** Registers a clickable area on a container screen that opens one or more JEI categories. */
    void addJeiClickArea(@NotNull String screenClass, int x, int y, int width, int height,
                         @NotNull List<String> categoryIds);

    /** Hides an item from JEI's ingredient list (queued if runtime is not yet available). */
    void hideJeiItem(@NotNull String itemId);

    /** Restores a previously hidden item in JEI's ingredient list. */
    void unhideJeiItem(@NotNull String itemId);

    /** Opens the JEI recipe GUI displaying the requested category IDs. */
    boolean showJeiCategories(@NotNull List<String> categoryIds);

    /** Updates the JEI ingredient search box text. */
    void setJeiFilterText(@NotNull String filterText);

    /** Returns the current JEI ingredient search box text. */
    @NotNull
    String getJeiFilterText();
}

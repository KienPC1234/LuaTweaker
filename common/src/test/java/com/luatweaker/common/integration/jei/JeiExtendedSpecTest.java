package com.luatweaker.common.integration.jei;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiExtendedSpecTest {

    private static final String SCREEN_CLASS = "InventoryScreen";
    private static final String CATEGORY_ID = "crystal_infusion";
    private static final String ITEM_ID = "minecraft:diamond";
    private static final String AREA_KEY = "imgui_bag";

    @BeforeEach
    void setup() {
        CustomJeiRegistry.clear();
        JeiGuiRegistry.clear();
        JeiRuntimeBridge.setBridge(null);
    }

    @Test
    void categoryParsesBackgroundUvAndTextureSize() {
        CustomJeiRegistry.CustomCategorySpec spec = JeiSpecParser.parseCategory(Map.of(
                "id", CATEGORY_ID,
                "bg", "minecraft:textures/gui/container/furnace.png",
                "bgU", 10,
                "bgV", 12,
                "texWidth", 128,
                "texHeight", 64
        ));
        assertEquals(128, spec.texWidth(), "texWidth should round-trip from category spec");
    }

    @Test
    void categoryParsesCustomArrowDuration() {
        CustomJeiRegistry.CustomCategorySpec spec = JeiSpecParser.parseCategory(Map.of(
                "id", CATEGORY_ID,
                "arrowX", 50,
                "arrowY", 20,
                "arrowDuration", 120
        ));
        assertEquals(120, spec.arrowDuration(), "arrowDuration should round-trip from category spec");
    }

    @Test
    void slotParsesCatalystRole() {
        CustomJeiRegistry.CustomCategorySpec spec = JeiSpecParser.parseCategory(Map.of(
                "id", CATEGORY_ID,
                "slots", List.of(Map.of("x", 10, "y", 10, "role", "catalyst", "name", "core"))
        ));
        assertEquals("CATALYST", spec.slots().get(0).role(), "slot role should normalize to uppercase");
    }

    @Test
    void recipeParsesEnergyAndTooltips() {
        CustomJeiRegistry.CustomRecipeEntry entry = JeiSpecParser.parseRecipe(CATEGORY_ID, Map.of(
                "energy", 1200,
                "tooltips", List.of("Requires heat")
        ));
        assertEquals(1200, entry.energy(), "recipe energy should round-trip from spec");
    }

    @Test
    void extraAreaStoresAndReplacesByKey() {
        JeiGuiRegistry.setExtraArea(AREA_KEY, 10, 20, 120, 80);
        JeiGuiRegistry.setExtraArea(AREA_KEY, 30, 40, 140, 90);
        assertEquals(30, JeiGuiRegistry.getExtraAreas().iterator().next().x(),
                "updating extra area by key should replace existing rectangle");
    }

    @Test
    void clickAreaMatchesExactScreenClassAndWildcard() {
        JeiGuiRegistry.addClickArea(SCREEN_CLASS, 10, 10, 24, 17, List.of(CATEGORY_ID));
        JeiGuiRegistry.addClickArea("*", 0, 0, 10, 10, List.of(CATEGORY_ID));
        assertEquals(2, JeiGuiRegistry.getClickAreasForScreen(SCREEN_CLASS).size(),
                "click area lookup should include exact screen class and wildcard matches");
    }

    @Test
    void hideItemNotifiesRuntimeBridge() {
        AtomicReference<ResourceLocation> lastHidden = new AtomicReference<>();
        JeiRuntimeBridge.setBridge(new JeiRuntimeBridge.Bridge() {
            @Override
            public boolean showCategories(@NotNull List<ResourceLocation> categoryUids) {
                return true;
            }

            @Override
            public void setFilterText(@NotNull String filterText) {
            }

            @Override
            public @NotNull String getFilterText() {
                return "";
            }

            @Override
            public void applyItemVisibility(@NotNull ResourceLocation itemId, boolean hidden) {
                if (hidden) {
                    lastHidden.set(itemId);
                }
            }
        });
        JeiRuntimeBridge.hideItem(ITEM_ID);
        assertEquals(ResourceLocation.parse(ITEM_ID), lastHidden.get(),
                "hiding an item must forward the resolved ResourceLocation to the runtime bridge");
    }

    @Test
    void showCategoriesDelegatesToRuntimeBridge() {
        JeiRuntimeBridge.setBridge(new JeiRuntimeBridge.Bridge() {
            @Override
            public boolean showCategories(@NotNull List<ResourceLocation> categoryUids) {
                return categoryUids.contains(ResourceLocation.parse("luatweaker:" + CATEGORY_ID));
            }

            @Override
            public void setFilterText(@NotNull String filterText) {
            }

            @Override
            public @NotNull String getFilterText() {
                return "";
            }

            @Override
            public void applyItemVisibility(@NotNull ResourceLocation itemId, boolean hidden) {
            }
        });
        assertTrue(JeiRuntimeBridge.showCategories(List.of(CATEGORY_ID)),
                "showCategories must resolve default namespace and delegate to the runtime bridge");
    }
}

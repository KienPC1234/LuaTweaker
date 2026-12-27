package com.luatweaker.neoforge.integration.jei;

import com.luatweaker.common.integration.jei.CustomJeiRegistry;
import com.luatweaker.common.integration.jei.JeiGuiRegistry;
import com.luatweaker.common.integration.jei.JeiRuntimeBridge;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Registers JEI GUI exclusion areas, clickable areas, and runtime callbacks
 * for {@link LuaTweakerJeiPlugin}.
 */
final class JeiPluginGuiBridge {

    private JeiPluginGuiBridge() {
    }

    static void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override
            public @NotNull Collection<Rect2i> getGuiExtraAreas() {
                List<Rect2i> rects = new ArrayList<>();
                for (JeiGuiRegistry.JeiExtraAreaSpec area : JeiGuiRegistry.getExtraAreas()) {
                    rects.add(new Rect2i(area.x(), area.y(), area.width(), area.height()));
                }
                return rects;
            }
        });

        registration.addGenericGuiContainerHandler(AbstractContainerScreen.class, new IGuiContainerHandler<>() {
            @Override
            public @NotNull Collection<IGuiClickableArea> getGuiClickableAreas(
                    @NotNull AbstractContainerScreen<?> containerScreen, double guiMouseX, double guiMouseY) {
                String className = containerScreen.getClass().getSimpleName();
                List<IGuiClickableArea> areas = new ArrayList<>();
                for (JeiGuiRegistry.JeiClickAreaSpec spec : JeiGuiRegistry.getClickAreasForScreen(className)) {
                    RecipeType<?>[] types = toRecipeTypes(spec.categoryUids());
                    if (types.length > 0) {
                        areas.add(IGuiClickableArea.createBasic(
                                spec.x(), spec.y(), spec.width(), spec.height(), types));
                    }
                }
                return areas;
            }
        });
    }

    static void attachRuntime(IJeiRuntime runtime) {
        JeiRuntimeBridge.Bridge bridge = new JeiRuntimeBridge.Bridge() {
            @Override
            public boolean showCategories(@NotNull List<ResourceLocation> categoryUids) {
                List<RecipeType<?>> types = List.of(toRecipeTypes(categoryUids));
                if (types.isEmpty()) {
                    return false;
                }
                Minecraft mc = Minecraft.getInstance();
                if (mc == null) {
                    return false;
                }
                mc.execute(() -> runtime.getRecipesGui().showTypes(types));
                return true;
            }

            @Override
            public void setFilterText(@NotNull String filterText) {
                runtime.getIngredientFilter().setFilterText(filterText);
            }

            @Override
            public @NotNull String getFilterText() {
                return runtime.getIngredientFilter().getFilterText();
            }

            @Override
            public void applyItemVisibility(@NotNull ResourceLocation itemId, boolean hidden) {
                Item item = JeiItemStackResolver.resolveItem(itemId.toString());
                if (item == null) {
                    return;
                }
                List<ItemStack> stacks = List.of(new ItemStack(item));
                if (hidden) {
                    runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, stacks);
                } else {
                    runtime.getIngredientManager().addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, stacks);
                }
            }
        };
        JeiRuntimeBridge.setBridge(bridge);
        for (ResourceLocation hiddenId : JeiRuntimeBridge.getHiddenItems()) {
            bridge.applyItemVisibility(hiddenId, true);
        }
    }

    static void detachRuntime() {
        JeiRuntimeBridge.setBridge(null);
    }

    private static RecipeType<?>[] toRecipeTypes(List<ResourceLocation> categoryUids) {
        List<RecipeType<?>> types = new ArrayList<>();
        for (ResourceLocation uid : categoryUids) {
            types.add(RecipeType.create(uid.getNamespace(), uid.getPath(),
                    CustomJeiRegistry.CustomRecipeEntry.class));
        }
        return types.toArray(new RecipeType<?>[0]);
    }
}

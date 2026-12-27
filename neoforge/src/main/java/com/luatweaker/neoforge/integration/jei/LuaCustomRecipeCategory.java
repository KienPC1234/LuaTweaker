package com.luatweaker.neoforge.integration.jei;

import com.luatweaker.common.integration.jei.CustomJeiRegistry;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class LuaCustomRecipeCategory implements IRecipeCategory<CustomJeiRegistry.CustomRecipeEntry> {

    private static final int META_TEXT_COLOR = 0xFF808080;
    private static final int META_TEXT_BOTTOM_OFFSET = 9;

    private final CustomJeiRegistry.CustomCategorySpec spec;
    private final RecipeType<CustomJeiRegistry.CustomRecipeEntry> recipeType;
    private final IDrawable background;
    private final IDrawable icon;
    @Nullable
    private final IDrawableAnimated animatedArrow;
    @Nullable
    private final IDrawableAnimated animatedFlame;

    public LuaCustomRecipeCategory(CustomJeiRegistry.CustomCategorySpec spec, IGuiHelper guiHelper) {
        this.spec = spec;
        this.recipeType = RecipeType.create(spec.uid().getNamespace(), spec.uid().getPath(),
                CustomJeiRegistry.CustomRecipeEntry.class);
        this.background = createBackground(spec, guiHelper);
        this.icon = guiHelper.createDrawableItemStack(resolveIconStack(spec));
        this.animatedArrow = createAnimatedArrow(spec, guiHelper);
        this.animatedFlame = createAnimatedFlame(spec, guiHelper);
    }

    @Nullable
    private static IDrawableAnimated createAnimatedArrow(CustomJeiRegistry.CustomCategorySpec specToDraw,
                                                         IGuiHelper guiHelper) {
        if (specToDraw.arrowX() < 0 || specToDraw.arrowY() < 0) {
            return null;
        }
        return guiHelper.createAnimatedRecipeArrow(specToDraw.arrowDuration());
    }

    @Nullable
    private static IDrawableAnimated createAnimatedFlame(CustomJeiRegistry.CustomCategorySpec specToDraw,
                                                         IGuiHelper guiHelper) {
        if (specToDraw.flameX() < 0 || specToDraw.flameY() < 0) {
            return null;
        }
        return guiHelper.createAnimatedRecipeFlame(specToDraw.flameDuration());
    }

    @NotNull
    public static LuaCustomRecipeCategory create(CustomJeiRegistry.CustomCategorySpec spec, IGuiHelper guiHelper) {
        return new LuaCustomRecipeCategory(spec, guiHelper);
    }

    private static IDrawable createBackground(CustomJeiRegistry.CustomCategorySpec specToDraw, IGuiHelper guiHelper) {
        String textureId = specToDraw.backgroundTexture();
        if (textureId != null && !textureId.isBlank()) {
            ResourceLocation tex = ResourceLocation.tryParse(textureId);
            if (tex != null) {
                return guiHelper.drawableBuilder(tex, specToDraw.bgU(), specToDraw.bgV(),
                                specToDraw.width(), specToDraw.height())
                        .setTextureSize(specToDraw.texWidth(), specToDraw.texHeight())
                        .build();
            }
        }
        return guiHelper.createBlankDrawable(specToDraw.width(), specToDraw.height());
    }

    @NotNull
    private static ItemStack resolveIconStack(CustomJeiRegistry.CustomCategorySpec specToDraw) {
        Item item = JeiItemStackResolver.resolveItem(specToDraw.iconItemId());
        return item != null ? new ItemStack(item) : new ItemStack(Items.FURNACE);
    }

    @Override
    @NotNull
    public RecipeType<CustomJeiRegistry.CustomRecipeEntry> getRecipeType() {
        return recipeType;
    }

    @Override
    @NotNull
    public Component getTitle() {
        return spec.title();
    }

    @Override
    @NotNull
    public IDrawable getBackground() {
        return background;
    }

    @Override
    @NotNull
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CustomJeiRegistry.CustomRecipeEntry recipe, IFocusGroup focuses) {
        LuaCategorySlotRenderer.populateSlots(builder, spec, recipe);
    }

    @Override
    public void draw(CustomJeiRegistry.CustomRecipeEntry recipe, IRecipeSlotsView recipeSlotsView,
                     GuiGraphics guiGraphics, double mouseX, double mouseY) {
        if (animatedArrow != null) {
            animatedArrow.draw(guiGraphics, spec.arrowX(), spec.arrowY());
        }
        if (animatedFlame != null) {
            animatedFlame.draw(guiGraphics, spec.flameX(), spec.flameY());
        }
        if (spec.showMetaText()) {
            drawMetaText(recipe, guiGraphics);
        }
    }

    private void drawMetaText(CustomJeiRegistry.CustomRecipeEntry recipe, GuiGraphics guiGraphics) {
        String meta = LuaCategorySlotRenderer.formatMetaText(recipe);
        if (meta.isEmpty()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        if (font == null) {
            return;
        }
        int textX = Math.max(0, spec.width() - font.width(meta) - 2);
        int textY = Math.max(0, spec.height() - META_TEXT_BOTTOM_OFFSET);
        guiGraphics.drawString(font, meta, textX, textY, META_TEXT_COLOR, false);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, CustomJeiRegistry.CustomRecipeEntry recipe,
                           IRecipeSlotsView recipeSlotsView, double mouseX, double mouseY) {
        for (String line : recipe.extraTooltips()) {
            if (line != null && !line.isBlank()) {
                tooltip.add(Component.literal(line));
            }
        }
    }
}

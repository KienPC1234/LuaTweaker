package com.luatweaker.neoforge.integration.jei;

import com.luatweaker.common.integration.jei.CustomJeiRegistry;
import com.luatweaker.common.integration.jei.JeiIngredientParser;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * Populates JEI slots, backgrounds, tooltips, and formats metadata text for
 * {@link LuaCustomRecipeCategory}.
 */
final class LuaCategorySlotRenderer {

    private static final String BG_OUTPUT = "output";
    private static final String BG_STANDARD = "standard";
    private static final double TICKS_PER_SECOND = 20.0;
    private static final double PERCENT_SCALE = 100.0;
    private static final double FULL_CHANCE = 1.0;
    private static final float ZERO_XP = 0.0f;

    private LuaCategorySlotRenderer() {
    }

    static void populateSlots(IRecipeLayoutBuilder builder,
                              CustomJeiRegistry.CustomCategorySpec spec,
                              CustomJeiRegistry.CustomRecipeEntry recipe) {
        int inIdx = 0;
        int outIdx = 0;
        List<CustomJeiRegistry.JeiIngredientSpec> rawInputs = recipe.rawInputs();
        List<CustomJeiRegistry.JeiIngredientSpec> rawOutputs = recipe.rawOutputs();

        for (CustomJeiRegistry.JeiSlotSpec slot : spec.slots()) {
            RecipeIngredientRole role = resolveRole(slot);
            IRecipeSlotBuilder slotBuilder = builder.addSlot(role, slot.x(), slot.y());
            applySlotStyle(slotBuilder, slot);
            if (role == RecipeIngredientRole.OUTPUT) {
                double chance = populateOutput(slotBuilder, recipe, rawOutputs, outIdx);
                outIdx++;
                attachSlotTooltip(slotBuilder, slot, chance);
            } else {
                populateInput(slotBuilder, recipe, rawInputs, inIdx);
                inIdx++;
                attachSlotTooltip(slotBuilder, slot, FULL_CHANCE);
            }
        }
    }

    static String formatMetaText(CustomJeiRegistry.CustomRecipeEntry recipe) {
        StringBuilder sb = new StringBuilder();
        if (recipe.cookTime() > 0) {
            sb.append(String.format(Locale.ROOT, "%.1fs", recipe.cookTime() / TICKS_PER_SECOND));
        }
        if (recipe.xp() > ZERO_XP) {
            if (!sb.isEmpty()) {
                sb.append(" | ");
            }
            sb.append(String.format(Locale.ROOT, "%.1f XP", recipe.xp()));
        }
        if (recipe.energy() > 0) {
            if (!sb.isEmpty()) {
                sb.append(" | ");
            }
            sb.append(recipe.energy()).append(" FE");
        }
        return sb.toString();
    }

    private static double populateOutput(IRecipeSlotBuilder slotBuilder,
                                         CustomJeiRegistry.CustomRecipeEntry recipe,
                                         List<CustomJeiRegistry.JeiIngredientSpec> rawOutputs,
                                         int index) {
        if (index < rawOutputs.size()) {
            CustomJeiRegistry.JeiIngredientSpec spec = rawOutputs.get(index);
            List<ItemStack> resolved = JeiIngredientParser.resolveStacks(spec);
            if (!resolved.isEmpty()) {
                slotBuilder.addItemStacks(resolved);
            }
            return spec.chance();
        }
        if (index < recipe.outputs().size()) {
            slotBuilder.addItemStack(recipe.outputs().get(index));
            return index < recipe.outputChances().size() ? recipe.outputChances().get(index) : FULL_CHANCE;
        }
        return FULL_CHANCE;
    }

    private static void populateInput(IRecipeSlotBuilder slotBuilder,
                                      CustomJeiRegistry.CustomRecipeEntry recipe,
                                      List<CustomJeiRegistry.JeiIngredientSpec> rawInputs,
                                      int index) {
        if (index < rawInputs.size()) {
            List<ItemStack> resolved = JeiIngredientParser.resolveStacks(rawInputs.get(index));
            if (!resolved.isEmpty()) {
                slotBuilder.addItemStacks(resolved);
            }
            return;
        }
        if (index < recipe.inputAlternatives().size() && !recipe.inputAlternatives().get(index).isEmpty()) {
            slotBuilder.addItemStacks(recipe.inputAlternatives().get(index));
        } else if (index < recipe.inputs().size()) {
            slotBuilder.addItemStack(recipe.inputs().get(index));
        }
    }

    private static RecipeIngredientRole resolveRole(CustomJeiRegistry.JeiSlotSpec slot) {
        if (slot.role() == null || slot.role().isBlank()) {
            return slot.isInput() ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
        }
        return switch (slot.role().toUpperCase(Locale.ROOT)) {
            case "OUTPUT" -> RecipeIngredientRole.OUTPUT;
            case "CATALYST" -> RecipeIngredientRole.CATALYST;
            case "RENDER_ONLY" -> RecipeIngredientRole.RENDER_ONLY;
            default -> RecipeIngredientRole.INPUT;
        };
    }

    private static void applySlotStyle(IRecipeSlotBuilder slotBuilder, CustomJeiRegistry.JeiSlotSpec slot) {
        if (BG_OUTPUT.equalsIgnoreCase(slot.background())) {
            slotBuilder.setOutputSlotBackground();
        } else if (BG_STANDARD.equalsIgnoreCase(slot.background())) {
            slotBuilder.setStandardSlotBackground();
        }
        if (slot.name() != null && !slot.name().isBlank()) {
            slotBuilder.setSlotName(slot.name());
        }
    }

    private static void attachSlotTooltip(IRecipeSlotBuilder slotBuilder,
                                          CustomJeiRegistry.JeiSlotSpec slot,
                                          double chance) {
        boolean hasChance = chance >= 0.0 && chance < FULL_CHANCE;
        boolean hasText = slot.tooltip() != null && !slot.tooltip().isBlank();
        if (!hasChance && !hasText) {
            return;
        }
        slotBuilder.addRichTooltipCallback((view, tooltip) -> {
            if (hasChance) {
                tooltip.add(Component.literal(String.format(Locale.ROOT, "Chance: %.0f%%", chance * PERCENT_SCALE)));
            }
            if (hasText) {
                tooltip.add(Component.literal(slot.tooltip()));
            }
        });
    }
}

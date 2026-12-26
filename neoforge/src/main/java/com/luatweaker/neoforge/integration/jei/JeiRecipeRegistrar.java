package com.luatweaker.neoforge.integration.jei;

import com.luatweaker.api.content.IContentService;
import com.luatweaker.api.content.IItemBuilder;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.common.integration.jei.CustomJeiRegistry;
import com.luatweaker.common.recipe.CommonRecipeManager;
import com.luatweaker.common.recipe.InterceptionHelper;
import com.luatweaker.common.util.CallbackFirewall;
import com.luatweaker.core.service.LuaServiceRegistry;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.vanilla.IJeiAnvilRecipe;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class JeiRecipeRegistrar {

    private JeiRecipeRegistrar() {
    }

    static void registerAnvil(IRecipeRegistration registration, IVanillaRecipeFactory factory) {
        List<IJeiAnvilRecipe> anvilRecipes = new ArrayList<>();
        for (CommonRecipeManager.AnvilData data : InterceptionHelper.getPendingAnvil()) {
            IJeiAnvilRecipe recipe = anvilRecipe(factory, data);
            if (recipe != null) {
                anvilRecipes.add(recipe);
            }
        }
        if (!anvilRecipes.isEmpty()) {
            registration.addRecipes(RecipeTypes.ANVIL, anvilRecipes);
        }
    }

    @Nullable
    private static IJeiAnvilRecipe anvilRecipe(IVanillaRecipeFactory factory, CommonRecipeManager.AnvilData data) {
        return CallbackFirewall.supply(() -> {
            List<ItemStack> left = JeiItemStackResolver.parseStacks(data.leftInput());
            List<ItemStack> right = JeiItemStackResolver.parseStacks(data.rightInput());
            ItemStack output = JeiItemStackResolver.parseOutput(data.output());
            if (left.isEmpty() || right.isEmpty() || output.isEmpty()) {
                return null;
            }
            return factory.createAnvilRecipe(left, right, List.of(output));
        }, null, LogStage.SYSTEM,
                () -> "Ignored invalid JEI anvil recipe for output '" + data.output() + "'");
    }

    static void registerBrewing(IRecipeRegistration registration, IVanillaRecipeFactory factory) {
        List<IJeiBrewingRecipe> brewingRecipes = new ArrayList<>();
        for (CommonRecipeManager.BrewingData data : InterceptionHelper.getPendingBrewing()) {
            IJeiBrewingRecipe recipe = brewingRecipe(factory, data);
            if (recipe != null) {
                brewingRecipes.add(recipe);
            }
        }
        if (!brewingRecipes.isEmpty()) {
            registration.addRecipes(RecipeTypes.BREWING, brewingRecipes);
        }
    }

    @Nullable
    private static IJeiBrewingRecipe brewingRecipe(IVanillaRecipeFactory factory,
                                                   CommonRecipeManager.BrewingData data) {
        return CallbackFirewall.supply(() -> buildBrewingRecipe(factory, data), null, LogStage.SYSTEM,
                () -> "Ignored invalid JEI brewing recipe for output potion '" + data.outputPotion() + "'");
    }

    @Nullable
    private static IJeiBrewingRecipe buildBrewingRecipe(IVanillaRecipeFactory factory,
                                                        CommonRecipeManager.BrewingData data) {
        List<ItemStack> catalystStacks = JeiItemStackResolver.parseStacks(data.ingredient());
        if (catalystStacks.isEmpty()) {
            return null;
        }
        ResourceLocation inputId = JeiItemStackResolver.parseResourceLocation(data.inputPotion());
        ResourceLocation outputId = JeiItemStackResolver.parseResourceLocation(data.outputPotion());
        if (inputId == null || outputId == null) {
            return null;
        }
        var inputHolderOpt = BuiltInRegistries.POTION.getHolder(
                ResourceKey.create(Registries.POTION, inputId));
        var outputHolderOpt = BuiltInRegistries.POTION.getHolder(
                ResourceKey.create(Registries.POTION, outputId));
        if (inputHolderOpt.isEmpty() || outputHolderOpt.isEmpty()) {
            return null;
        }
        ItemStack inputPotion = PotionContents.createItemStack(Items.POTION, inputHolderOpt.get());
        ItemStack outputPotion = PotionContents.createItemStack(Items.POTION, outputHolderOpt.get());
        return factory.createBrewingRecipe(catalystStacks, inputPotion, outputPotion);
    }

    static void registerItemInfo(IRecipeRegistration registration) {
        Object contentObj = LuaServiceRegistry.get("Content");
        if (!(contentObj instanceof IContentService contentService)) {
            return;
        }
        for (IItemBuilder item : contentService.getRegisteredItems()) {
            if (item.getTooltips().isEmpty()) {
                continue;
            }
            String rawId = item.getId();
            String fullId = rawId.contains(":") ? rawId : ("luatweaker:" + rawId);
            Item mcItem = JeiItemStackResolver.resolveItem(fullId);
            if (mcItem == null) {
                continue;
            }
            List<Component> lines = item.getTooltips().stream()
                    .map(line -> (Component) Component.literal(line))
                    .toList();
            registration.addIngredientInfo(mcItem, lines.toArray(new Component[0]));
        }
    }

    static void registerCustomRecipes(IRecipeRegistration registration) {
        for (CustomJeiRegistry.CustomCategorySpec spec : CustomJeiRegistry.getCategories()) {
            RecipeType<CustomJeiRegistry.CustomRecipeEntry> recipeType = RecipeType.create(
                    spec.uid().getNamespace(), spec.uid().getPath(), CustomJeiRegistry.CustomRecipeEntry.class);
            List<CustomJeiRegistry.CustomRecipeEntry> recipes = CustomJeiRegistry.getRecipesForCategory(spec.uid());
            if (!recipes.isEmpty()) {
                registration.addRecipes(recipeType, recipes);
            }
        }
    }
}

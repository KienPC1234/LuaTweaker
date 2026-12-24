package com.luatweaker.recipes;

import com.luatweaker.api.recipe.IRecipeManagerService;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaFunction;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.wrapper.IngredientWrapper;
import com.luatweaker.api.wrapper.ItemCount;
import com.luatweaker.core.bind.LuaBinder;

/**
 * Binds the Anvil and Brewing builder DSLs:
 * {@code Recipe.Anvil(id):LeftInput(...):RightInput(...):Output(...):ExpCost(n):Register()}
 * and {@code Recipe.Brewing(id):InputPotion(...):Ingredient(...):OutputPotion(...):Register()}.
 */
final class RecipeSpecialBuilders {

    private static final int DEFAULT_ANVIL_EXP_COST = 1;

    private RecipeSpecialBuilders() {
    }

    static void bindAnvilAndBrewingBuilders(ILuaEngine engine, ILuaTable recipeTable,
                                            IRecipeManagerService service) {
        RecipeSpecialBuildersBinding.bindAnvil(engine, recipeTable, service);
        RecipeSpecialBuildersBinding.bindBrewing(engine, recipeTable, service);
    }

    private static final class RecipeSpecialBuildersBinding {

        static void bindAnvil(ILuaEngine engine, ILuaTable recipeTable, IRecipeManagerService service) {
            recipeTable.rawset("Anvil", args -> {
                int off = LuaBinder.getOffset(args);
                String id = RecipeBindingSupport.idArg(args, off, "Recipe.Anvil");
                ILuaTable builder = engine.createTable();
                AnvilState state = new AnvilState();
                bindAnvilInputs(builder, state);
                RecipeBindingSupport.bindOutputWithCount(builder, state.output);
                bindAnvilExpCost(builder, state);
                builder.rawset(RecipeBindingSupport.METHOD_REGISTER, a -> {
                    String desc = "Recipe.Anvil('" + id + "')";
                    RecipeBindingSupport.requireField(desc, "Output", state.output[0] != null);
                    RecipeBindingSupport.requireField(desc, "LeftInput", state.left[0] != null);
                    RecipeBindingSupport.requireField(desc, "RightInput", state.right[0] != null);
                    if (state.expCost[0] < 0) {
                        throw new IllegalArgumentException(desc + " ExpCost must be >= 0");
                    }
                    service.addAnvil(id, state.output[0], state.left[0], state.right[0], state.expCost[0]);
                    return builder;
                });
                return builder;
            });
        }

        private static void bindAnvilInputs(ILuaTable builder, AnvilState state) {
            bindAlias(builder, "LeftInput", a -> {
                RecipeBindingSupport.bindFirstIngredientTo(a, v -> state.left[0] = v);
                return builder;
            });
            bindAlias(builder, "RightInput", a -> {
                RecipeBindingSupport.bindFirstIngredientTo(a, v -> state.right[0] = v);
                return builder;
            });
        }

        private static void bindAnvilExpCost(ILuaTable builder, AnvilState state) {
            bindAlias(builder, "ExpCost", a -> {
                RecipeBindingSupport.bindFirstIntTo(a, v -> state.expCost[0] = v);
                return builder;
            });
        }

        static void bindBrewing(ILuaEngine engine, ILuaTable recipeTable, IRecipeManagerService service) {
            recipeTable.rawset("Brewing", args -> {
                int off = LuaBinder.getOffset(args);
                String id = RecipeBindingSupport.idArg(args, off, "Recipe.Brewing");
                ILuaTable builder = engine.createTable();
                BrewingState state = new BrewingState();
                bindBrewingPart(builder, state, "InputPotion", true);
                bindAlias(builder, "Ingredient", a -> {
                    RecipeBindingSupport.bindFirstIngredientTo(a, v -> state.ingredient[0] = v);
                    return builder;
                });
                bindBrewingPart(builder, state, "OutputPotion", false);
                builder.rawset(RecipeBindingSupport.METHOD_REGISTER, a -> {
                    String desc = "Recipe.Brewing('" + id + "')";
                    RecipeBindingSupport.requireField(desc, "InputPotion", state.inputPotion[0] != null);
                    RecipeBindingSupport.requireField(desc, "Ingredient", state.ingredient[0] != null);
                    RecipeBindingSupport.requireField(desc, "OutputPotion", state.outputPotion[0] != null);
                    service.addBrewing(id, state.outputPotion[0], state.inputPotion[0],
                            state.ingredient[0]);
                    return builder;
                });
                return builder;
            });
        }

        private static void bindBrewingPart(ILuaTable builder, BrewingState state,
                                            String name, boolean input) {
            bindAlias(builder, name, a -> {
                int aOff = LuaBinder.getOffset(a);
                if (RecipeBindingSupport.hasMinArgs(a, aOff, 1)) {
                    String potion = a[aOff].asString().trim();
                    if (potion.isEmpty()) {
                        throw new IllegalArgumentException("Recipe.Brewing " + name + " must not be blank");
                    }
                    if (input) {
                        state.inputPotion[0] = potion;
                    } else {
                        state.outputPotion[0] = potion;
                    }
                }
                return builder;
            });
        }
    }

    private static void bindAlias(ILuaTable builder, String name, ILuaFunction function) {
        builder.rawset(name, function);
        if (!name.isEmpty()) {
            String camel = Character.toLowerCase(name.charAt(0)) + name.substring(1);
            if (!camel.equals(name)) {
                builder.rawset(camel, function);
            }
        }
    }

    private static final class AnvilState {
        final IngredientWrapper[] left = new IngredientWrapper[1];
        final IngredientWrapper[] right = new IngredientWrapper[1];
        final ItemCount[] output = new ItemCount[1];
        final int[] expCost;

        AnvilState() {
            expCost = new int[] { DEFAULT_ANVIL_EXP_COST };
        }
    }

    private static final class BrewingState {
        final String[] inputPotion = new String[1];
        final IngredientWrapper[] ingredient = new IngredientWrapper[1];
        final String[] outputPotion = new String[1];
    }
}

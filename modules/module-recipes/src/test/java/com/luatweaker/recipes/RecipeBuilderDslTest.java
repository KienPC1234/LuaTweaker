package com.luatweaker.recipes;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.logger.AsyncFileLogger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Covers the documented recipe builder DSLs and their fail-fast validation. */
class RecipeBuilderDslTest extends RecipeScriptFixture {

    @AfterAll
    static void shutdownLogger() {
        AsyncFileLogger.get().shutdown();
    }

    @Test
    void anvilBuilderRegistersWithCost() {
        ILuaEngine engine = newBoundEngine();
        engine.executeStringOrThrow("""
                Recipe.Anvil('mymod:ruby_enchant')
                    :LeftInput('minecraft:diamond_sword')
                    :RightInput('minecraft:netherite_ingot')
                    :Output('minecraft:diamond_sword', 1)
                    :ExpCost(5)
                    :Register()
                """, "AnvilBuilderTest");

        assertAll("the anvil builder must forward id, output and cost",
                () -> assertEquals(1, recipeHandler.addedAnvils.size(),
                        "Recipe.Anvil must register exactly one anvil recipe"),
                () -> assertTrue(recipeHandler.addedAnvils.get(0)
                                .startsWith("mymod:ruby_enchant -> minecraft:diamond_swordx1"),
                        "the anvil builder must forward id and output: " + recipeHandler.addedAnvils),
                () -> assertTrue(recipeHandler.addedAnvils.get(0).endsWith("cost=5"),
                        "the anvil builder must forward ExpCost: " + recipeHandler.addedAnvils));
    }

    @Test
    void brewingBuilderRegistersPotionsAndIngredient() {
        ILuaEngine engine = newBoundEngine();
        engine.executeStringOrThrow("""
                Recipe.Brewing('mymod:ruby_potion')
                    :InputPotion('minecraft:water')
                    :Ingredient('mymod:ruby')
                    :OutputPotion('minecraft:healing')
                    :Register()
                """, "BrewingBuilderTest");

        assertAll("the brewing builder must forward all recipe fields",
                () -> assertEquals(1, recipeHandler.addedBrewings.size(),
                        "Recipe.Brewing must register exactly one brewing recipe"),
                () -> assertTrue(recipeHandler.addedBrewings.get(0)
                                .startsWith("mymod:ruby_potion|minecraft:healing|minecraft:water|"),
                        "the brewing builder must forward id, output, input and ingredient: "
                                + recipeHandler.addedBrewings));
    }

    @Test
    void anvilBuilderWithoutRequiredFieldsFailsLoudly() {
        ILuaEngine engine = newBoundEngine();

        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow("Recipe.Anvil('mymod:bad'):Register()", "BadAnvilBuilder"),
                "an incomplete anvil builder must fail instead of silently registering nothing");
    }

    @Test
    void shapedBuilderWithoutPatternFailsLoudly() {
        ILuaEngine engine = newBoundEngine();

        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow(
                        "Recipe.Shaped('mymod:bad'):Output('minecraft:stone'):Register()", "BadShapedBuilder"),
                "a shaped builder without Pattern must fail instead of silently registering nothing");
    }

    @Test
    void shapedBuilderWithUnboundKeyFailsLoudly() {
        ILuaEngine engine = newBoundEngine();

        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow("""
                        Recipe.Shaped('mymod:bad')
                            :Pattern({ ' A ', ' B ' })
                            :Key('A', 'minecraft:stone')
                            :Output('minecraft:stone')
                            :Register()
                        """, "UnboundKeyShapedBuilder"),
                "a pattern symbol without a matching Key() must fail at Register()");
    }

    @Test
    void cookingBuilderWithoutCookingTimeFailsLoudly() {
        ILuaEngine engine = newBoundEngine();

        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow("""
                        Recipe.Smelting('mymod:bad')
                            :Input('minecraft:raw_iron')
                            :Output('minecraft:iron_ingot')
                            :CookingTime(0)
                            :Register()
                        """, "ZeroCookingTimeBuilder"),
                "a non-positive CookingTime must be rejected");
    }

    @Test
    void customBuilderRegistersOnlyOnceOnRegister() {
        ILuaEngine engine = newBoundEngine();
        engine.executeStringOrThrow("""
                Recipe.Custom('create:mixing', 'mymod:mix', { output = 'mymod:tea' })
                    :Register()
                """, "CustomBuilderOnceTest");

        assertEquals(1, recipeHandler.customRecipes.size(),
                "Recipe.Custom followed by Register must register once, not twice");
    }

    @Test
    void customBuilderWithoutDataFailsLoudly() {
        ILuaEngine engine = newBoundEngine();

        assertThrows(IllegalStateException.class,
                () -> engine.executeStringOrThrow(
                        "Recipe.Custom('create:mixing', 'mymod:mix'):Register()", "CustomBuilderNoData"),
                "Recipe.Custom without Data must fail instead of silently registering nothing");
    }
}

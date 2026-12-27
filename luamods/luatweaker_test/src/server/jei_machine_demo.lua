-- ================================================================
-- LuaTweaker Test: Custom JEI Machine Category Demo
-- Exercises the extended JEI primitives:
--   * Custom slot roles (INPUT, CATALYST, OUTPUT) + backgrounds + tooltips
--   * Animated arrow & flame with custom durations
--   * Metadata text (cookTime, XP, FE)
--   * Recipe entries with item count, #tag cycling, chance %, tooltips
-- ================================================================
local Recipe = require("LuaTweaker.Recipe")

Recipe.NewJeiCategory("luatweaker:crystal_infusion")
    :Title("Crystal Infusion")
    :Icon("luatweaker:crystal_infuser")
    :Size(166, 76)
    :Catalyst("luatweaker:crystal_infuser")
    :Slot(16, 14, "INPUT", "standard", "primary_input", "Primary material")
    :Slot(16, 38, "INPUT", "standard", "secondary_input", "Secondary dust or tag")
    :Slot(73, 46, "CATALYST", "standard", "focus_catalyst", "Focus catalyst (not consumed)")
    :Slot(118, 25, "OUTPUT", "output", "main_output", "Infused machine output")
    :Flame(44, 39, 240)
    :Arrow(70, 25, 80)
    :ShowMetaText(true)
    :Register()

Recipe.AddJeiRecipe("luatweaker:crystal_infusion", {
    inputs = {
        { id = "luatweaker:crystal_shard", count = 2 },
        { id = "minecraft:redstone", count = 1 },
        "minecraft:amethyst_shard"
    },
    outputs = {
        { id = "luatweaker:crystal_block", count = 1, chance = 0.85 }
    },
    cookTime = 100,
    xp = 1.5,
    energy = 1200,
    tooltips = {
        "Crystal Infuser demo recipe",
        "Check output slot tooltip for chance %"
    }
})

Recipe.AddJeiRecipe("luatweaker:crystal_infusion", {
    inputs = {
        "minecraft:diamond",
        { tag = "minecraft:planks", count = 2 },
        "luatweaker:crystal_shard"
    },
    outputs = {
        { id = "luatweaker:crystal_shard", count = 2, chance = 1.0 }
    },
    cookTime = 60,
    xp = 0.8,
    energy = 600,
    tooltips = {
        "Tag input cycles through #minecraft:planks"
    }
})

print("[LuaTweakerTest] Custom JEI category registered: luatweaker:crystal_infusion (2 recipes)")

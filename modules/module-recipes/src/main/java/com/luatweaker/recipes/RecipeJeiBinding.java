package com.luatweaker.recipes;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.recipe.IRecipeManagerService;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;
import com.luatweaker.integration.jei.IJeiRecipeService;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Binds JEI category builders and delegates recipe/runtime bindings to collaborators. */
final class RecipeJeiBinding {

    private RecipeJeiBinding() {
    }

    static void bindJeiBindings(ILuaEngine engine, ILuaTable recipeTable, IRecipeManagerService service) {
        bindJeiCategory(engine, recipeTable, service);
        RecipeJeiRecipeBinding.bindAddRecipe(recipeTable, service);
        RecipeJeiRuntimeBinding.bindRuntimeAndGui(engine, recipeTable);
    }

    private static void bindJeiCategory(ILuaEngine engine, ILuaTable recipeTable, IRecipeManagerService service) {
        recipeTable.rawset("NewJeiCategory", args -> {
            int off = LuaBinder.getOffset(args);
            ILuaTable builder = engine.createTable();
            Map<String, Object> spec = new ConcurrentHashMap<>();
            spec.put("id", args[off].asString());
            List<String> catalysts = new ArrayList<>();
            List<Map<String, Object>> slots = new ArrayList<>();
            spec.put("catalysts", catalysts);
            spec.put("slots", slots);
            spec.put("width", 150);
            spec.put("height", 60);

            bindBasics(builder, spec, catalysts);
            bindWidgets(builder, spec, slots, service);
            return builder;
        });
    }

    private static void bindBasics(ILuaTable builder, Map<String, Object> spec, List<String> catalysts) {
        builder.rawset("Title", a -> {
            RecipeBindingSupport.bindFirstString(a, v -> spec.put("title", v));
            return builder;
        });
        builder.rawset("Icon", a -> {
            RecipeBindingSupport.bindFirstString(a, v -> spec.put("icon", v));
            return builder;
        });
        builder.rawset("Background", a -> {
            applyBackground(a, spec);
            return builder;
        });
        builder.rawset("Size", a -> {
            int aOff = LuaBinder.getOffset(a);
            if (RecipeBindingSupport.hasMinArgs(a, aOff, 2)) {
                spec.put("width", a[aOff].asInt());
                spec.put("height", a[aOff + 1].asInt());
            }
            return builder;
        });
        builder.rawset("Catalyst", a -> {
            RecipeBindingSupport.bindFirstString(a, catalysts::add);
            return builder;
        });
        builder.rawset("ShowMetaText", a -> {
            int aOff = LuaBinder.getOffset(a);
            if (RecipeBindingSupport.hasMinArgs(a, aOff, 1)) {
                spec.put("showMetaText", a[aOff].asBoolean());
            }
            return builder;
        });
    }

    private static void applyBackground(ILuaValue[] args, Map<String, Object> spec) {
        int off = LuaBinder.getOffset(args);
        if (!RecipeBindingSupport.hasMinArgs(args, off, 1)) {
            return;
        }
        spec.put("bg", args[off].asString());
        if (RecipeBindingSupport.hasMinArgs(args, off, 3)) {
            spec.put("bgU", args[off + 1].asInt());
            spec.put("bgV", args[off + 2].asInt());
        }
        if (RecipeBindingSupport.hasMinArgs(args, off, 5)) {
            spec.put("texWidth", args[off + 3].asInt());
            spec.put("texHeight", args[off + 4].asInt());
        }
    }

    private static void bindWidgets(ILuaTable builder, Map<String, Object> spec,
                                    List<Map<String, Object>> slots, IRecipeManagerService service) {
        builder.rawset("Slot", a -> {
            addSlotSpec(a, slots);
            return builder;
        });
        builder.rawset("Arrow", a -> {
            applyWidget(a, spec, "arrowX", "arrowY", "arrowDuration");
            return builder;
        });
        builder.rawset("Flame", a -> {
            applyWidget(a, spec, "flameX", "flameY", "flameDuration");
            return builder;
        });
        builder.rawset(RecipeBindingSupport.METHOD_REGISTER, a -> {
            if (service instanceof IJeiRecipeService jei) {
                jei.addJeiCategory(spec);
            } else {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "[Recipes] NewJeiCategory ignored: recipe service has no JEI integration.");
            }
            return builder;
        });
    }

    private static void addSlotSpec(ILuaValue[] args, List<Map<String, Object>> slots) {
        int off = LuaBinder.getOffset(args);
        if (!RecipeBindingSupport.hasMinArgs(args, off, 2)) {
            return;
        }
        Map<String, Object> slotMap = new ConcurrentHashMap<>();
        slotMap.put("x", args[off].asInt());
        slotMap.put("y", args[off + 1].asInt());
        applySlotRole(args, off, slotMap);
        putOptionalString(args, off + 3, slotMap, "background");
        putOptionalString(args, off + 4, slotMap, "name");
        putOptionalString(args, off + 5, slotMap, "tooltip");
        slots.add(slotMap);
    }

    private static void applySlotRole(ILuaValue[] args, int off, Map<String, Object> slotMap) {
        if (args.length <= off + 2 || args[off + 2].isNil()) {
            slotMap.put("isInput", true);
            return;
        }
        ILuaValue roleOrBool = args[off + 2];
        if (roleOrBool.isString()) {
            slotMap.put("role", roleOrBool.asString());
        } else {
            slotMap.put("isInput", roleOrBool.asBoolean());
        }
    }

    private static void putOptionalString(ILuaValue[] args, int index, Map<String, Object> dst, String key) {
        if (args.length > index && !args[index].isNil()) {
            dst.put(key, args[index].asString());
        }
    }

    private static void applyWidget(ILuaValue[] args, Map<String, Object> spec,
                                    String xKey, String yKey, String durationKey) {
        int off = LuaBinder.getOffset(args);
        if (!RecipeBindingSupport.hasMinArgs(args, off, 2)) {
            return;
        }
        spec.put(xKey, args[off].asInt());
        spec.put(yKey, args[off + 1].asInt());
        if (RecipeBindingSupport.hasMinArgs(args, off, 3) && !args[off + 2].isNil()) {
            spec.put(durationKey, args[off + 2].asInt());
        }
    }
}

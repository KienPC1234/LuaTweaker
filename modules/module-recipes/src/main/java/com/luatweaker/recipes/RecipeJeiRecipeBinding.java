package com.luatweaker.recipes;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.recipe.IRecipeManagerService;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;
import com.luatweaker.integration.jei.IJeiRecipeService;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Parses Lua recipe maps and binds {@code Recipe.AddJeiRecipe}. */
final class RecipeJeiRecipeBinding {

    private RecipeJeiRecipeBinding() {
    }

    static void bindAddRecipe(ILuaTable recipeTable, IRecipeManagerService service) {
        recipeTable.rawset("AddJeiRecipe", args -> {
            int off = LuaBinder.getOffset(args);
            if (!RecipeBindingSupport.hasMinArgs(args, off, 2) || !args[off + 1].isTable()) {
                return null;
            }
            Map<String, Object> recipeMap = buildJeiRecipeMap(args[off + 1].asTable());
            if (service instanceof IJeiRecipeService jei) {
                jei.addJeiRecipe(args[off].asString(), recipeMap);
            } else {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "[Recipes] AddJeiRecipe ignored: recipe service has no JEI integration.");
            }
            return null;
        });
    }

    private static Map<String, Object> buildJeiRecipeMap(ILuaTable tbl) {
        Map<String, Object> recipeMap = new ConcurrentHashMap<>();
        putIngredientList(tbl, recipeMap, "inputs");
        putIngredientList(tbl, recipeMap, "outputs");
        putNumber(tbl, recipeMap, "xp", false);
        putCookTime(tbl, recipeMap);
        putNumber(tbl, recipeMap, "energy", true);
        ILuaValue tooltipsVal = tbl.rawget("tooltips");
        if (tooltipsVal.isTable()) {
            recipeMap.put("tooltips", readStringList(tooltipsVal.asTable()));
        }
        return recipeMap;
    }

    private static void putIngredientList(ILuaTable src, Map<String, Object> dst, String key) {
        ILuaValue val = src.rawget(key);
        if (val.isTable()) {
            dst.put(key, readIngredientList(val.asTable()));
        }
    }

    private static void putCookTime(ILuaTable src, Map<String, Object> dst) {
        ILuaValue timeVal = src.rawget("cookTime");
        if (timeVal.isNil()) {
            timeVal = src.rawget("time");
        }
        if (!timeVal.isNil() && timeVal.toJavaObject() instanceof Number timeNum) {
            dst.put("cookTime", timeNum.intValue());
        }
    }

    private static void putNumber(ILuaTable src, Map<String, Object> dst, String key, boolean asInt) {
        ILuaValue val = src.rawget(key);
        if (!val.isNil() && val.toJavaObject() instanceof Number num) {
            dst.put(key, asInt ? num.intValue() : num.floatValue());
        }
    }

    private static List<Object> readIngredientList(ILuaTable listTbl) {
        List<Object> list = new ArrayList<>();
        for (int i = 1; i <= listTbl.length(); i++) {
            ILuaValue val = listTbl.rawget(i);
            if (val.isTable()) {
                list.add(readIngredientMap(val.asTable()));
            } else if (!val.isNil()) {
                list.add(val.asString());
            }
        }
        return list;
    }

    private static Map<String, Object> readIngredientMap(ILuaTable entry) {
        Map<String, Object> map = new ConcurrentHashMap<>();
        putStringIfPresent(entry, map, "id");
        putStringIfPresent(entry, map, "tag");
        putDoubleIfPresent(entry, map, "count");
        putDoubleIfPresent(entry, map, "chance");
        return map;
    }

    private static void putStringIfPresent(ILuaTable src, Map<String, Object> dst, String key) {
        ILuaValue value = src.rawget(key);
        if (!value.isNil() && value.isString()) {
            dst.put(key, value.asString());
        }
    }

    private static void putDoubleIfPresent(ILuaTable src, Map<String, Object> dst, String key) {
        ILuaValue value = src.rawget(key);
        if (!value.isNil() && value.toJavaObject() instanceof Number num) {
            dst.put(key, num.doubleValue());
        }
    }

    static List<String> readStringList(ILuaTable listTbl) {
        List<String> list = new ArrayList<>();
        for (int i = 1; i <= listTbl.length(); i++) {
            ILuaValue value = listTbl.rawget(i);
            if (!value.isNil()) {
                list.add(value.asString());
            }
        }
        return list;
    }
}

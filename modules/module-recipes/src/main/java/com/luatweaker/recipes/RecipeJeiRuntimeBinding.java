package com.luatweaker.recipes;

import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.integration.jei.IJeiGuiService;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Binds JEI GUI exclusion areas, click areas, visibility, and runtime query helpers. */
final class RecipeJeiRuntimeBinding {

    private static final String SERVICE_KEY = "JeiGuiService";

    private RecipeJeiRuntimeBinding() {
    }

    static void bindRuntimeAndGui(ILuaEngine engine, ILuaTable recipeTable) {
        bindAreas(recipeTable);
        bindVisibilityAndRuntime(engine, recipeTable);
    }

    @Nullable
    private static IJeiGuiService guiService() {
        Object service = LuaServiceRegistry.get(SERVICE_KEY);
        return service instanceof IJeiGuiService gui ? gui : null;
    }

    private static void bindAreas(ILuaTable recipeTable) {
        recipeTable.rawset("SetJeiExtraArea", args -> {
            int off = LuaBinder.getOffset(args);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 5)) {
                jei.setJeiExtraArea(args[off].asString(), args[off + 1].asInt(),
                        args[off + 2].asInt(), args[off + 3].asInt(), args[off + 4].asInt());
            }
            return null;
        });

        recipeTable.rawset("RemoveJeiExtraArea", args -> {
            int off = LuaBinder.getOffset(args);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 1)) {
                jei.removeJeiExtraArea(args[off].asString());
            }
            return null;
        });

        recipeTable.rawset("AddJeiClickArea", args -> {
            int off = LuaBinder.getOffset(args);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 6)) {
                jei.addJeiClickArea(args[off].asString(), args[off + 1].asInt(),
                        args[off + 2].asInt(), args[off + 3].asInt(), args[off + 4].asInt(),
                        readCategoryList(args[off + 5]));
            }
            return null;
        });
    }

    private static void bindVisibilityAndRuntime(ILuaEngine engine, ILuaTable recipeTable) {
        recipeTable.rawset("HideJeiItem", args -> {
            int off = LuaBinder.getOffset(args);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 1)) {
                jei.hideJeiItem(args[off].asString());
            }
            return null;
        });

        recipeTable.rawset("UnhideJeiItem", args -> {
            int off = LuaBinder.getOffset(args);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 1)) {
                jei.unhideJeiItem(args[off].asString());
            }
            return null;
        });

        recipeTable.rawset("ShowJeiCategories", args -> {
            int off = showCategoriesOffset(args, recipeTable);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 1)) {
                return engine.wrapBoolean(jei.showJeiCategories(readCategoryList(args[off])));
            }
            return engine.wrapBoolean(false);
        });

        recipeTable.rawset("SetJeiFilterText", args -> {
            int off = LuaBinder.getOffset(args);
            IJeiGuiService jei = guiService();
            if (jei != null && RecipeBindingSupport.hasMinArgs(args, off, 1)) {
                jei.setJeiFilterText(args[off].asString());
            }
            return null;
        });

        recipeTable.rawset("GetJeiFilterText", args -> {
            IJeiGuiService jei = guiService();
            return engine.wrapString(jei == null ? "" : jei.getJeiFilterText());
        });
    }

    private static int showCategoriesOffset(ILuaValue[] args, ILuaTable recipeTable) {
        return args.length >= 2 && recipeTable.equals(args[0]) ? 1 : 0;
    }

    private static List<String> readCategoryList(ILuaValue value) {
        if (value.isTable()) {
            return RecipeJeiRecipeBinding.readStringList(value.asTable());
        }
        return value.isNil() ? List.of() : List.of(value.asString());
    }
}

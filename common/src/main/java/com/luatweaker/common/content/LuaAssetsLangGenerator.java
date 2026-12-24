package com.luatweaker.common.content;

import com.google.gson.JsonObject;
import com.luatweaker.api.content.IBlockBuilder;
import com.luatweaker.api.content.IContentService;
import com.luatweaker.api.content.ICreativeTabBuilder;
import com.luatweaker.api.content.IDatapackService;
import com.luatweaker.api.content.IEntityBuilder;
import com.luatweaker.api.content.IFluidBuilder;
import com.luatweaker.api.content.IItemBuilder;
import com.luatweaker.api.content.MobEffectDefinition;
import com.luatweaker.content.EffectRegistry;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates virtual language assets ({@code assets/<namespace>/lang/en_us.json})
 * for custom items, blocks, fluids, tabs, entities, and effects.
 *
 * <p>Entries are grouped by content namespace and written through {@link LangFileMerger},
 * which merges modder-shipped language files (physical or virtual) over the defaults.</p>
 */
final class LuaAssetsLangGenerator {

    private static final String LANG_ITEM_PREFIX = "item.";
    private static final String LANG_BLOCK_PREFIX = "block.";
    private static final String LANG_FLUID_PREFIX = "fluid.";
    private static final String LANG_FLUID_TYPE_PREFIX = "fluid_type.";
    private static final String LANG_EFFECT_PREFIX = "effect.";
    private static final String LANG_ENTITY_PREFIX = "entity.";
    private static final String LANG_TAB_PREFIX = "itemGroup.";
    private static final String BUCKET_SUFFIX = "_bucket";

    private final File luaDir;
    private final IContentService contentService;
    private final IDatapackService datapackService;

    LuaAssetsLangGenerator(@NotNull File luaDir,
                           @NotNull IContentService contentService,
                           @NotNull IDatapackService datapackService) {
        this.luaDir = luaDir;
        this.contentService = contentService;
        this.datapackService = datapackService;
    }

    void injectLanguageFiles() {
        Map<String, JsonObject> byNamespace = new ConcurrentHashMap<>();
        addItemLangEntries(byNamespace);
        addBlockLangEntries(byNamespace);
        addTabLangEntries(byNamespace);
        addFluidLangEntries(byNamespace);
        addEntityLangEntries(byNamespace);
        addMobEffectLangEntries(byNamespace);
        LangFileMerger merger = new LangFileMerger(luaDir, datapackService);
        for (Map.Entry<String, JsonObject> entry : byNamespace.entrySet()) {
            merger.writeMergedLangFile(entry.getKey(), entry.getValue());
        }
    }

    private static JsonObject langFor(Map<String, JsonObject> byNamespace, String namespace) {
        return byNamespace.computeIfAbsent(namespace, ignored -> new JsonObject());
    }

    private void addMobEffectLangEntries(Map<String, JsonObject> byNamespace) {
        for (MobEffectDefinition definition : EffectRegistry.getMobEffects().values()) {
            String[] parts = LangText.parseId(definition.id());
            String name = definition.displayName() != null && !definition.displayName().isBlank()
                    ? LangText.stripEmojis(definition.displayName()) : LangText.capitalize(parts[1]);
            langFor(byNamespace, parts[0])
                    .addProperty(LANG_EFFECT_PREFIX + parts[0] + "." + parts[1], name);
        }
    }

    private void addItemLangEntries(Map<String, JsonObject> byNamespace) {
        for (IItemBuilder builder : contentService.getRegisteredItems()) {
            String[] parts = LangText.parseId(builder.getId());
            String name = builder.getDisplayName() != null && !builder.getDisplayName().isBlank()
                    ? LangText.stripEmojis(builder.getDisplayName()) : LangText.capitalize(parts[1]);
            langFor(byNamespace, parts[0])
                    .addProperty(LANG_ITEM_PREFIX + parts[0] + "." + parts[1], name);
        }
    }

    private void addBlockLangEntries(Map<String, JsonObject> byNamespace) {
        for (IBlockBuilder builder : contentService.getRegisteredBlocks()) {
            String[] parts = LangText.parseId(builder.getId());
            String name = builder.getDisplayName() != null && !builder.getDisplayName().isBlank()
                    ? LangText.stripEmojis(builder.getDisplayName()) : LangText.capitalize(parts[1]);
            JsonObject lang = langFor(byNamespace, parts[0]);
            lang.addProperty(LANG_BLOCK_PREFIX + parts[0] + "." + parts[1], name);
            lang.addProperty(LANG_ITEM_PREFIX + parts[0] + "." + parts[1], name);
        }
    }

    private void addTabLangEntries(Map<String, JsonObject> byNamespace) {
        for (ICreativeTabBuilder tab : contentService.getRegisteredTabs()) {
            String[] parts = LangText.parseId(tab.getId());
            String name = tab.getTitle() != null && !tab.getTitle().isBlank()
                    ? LangText.stripEmojis(tab.getTitle()) : LangText.capitalize(parts[1]);
            langFor(byNamespace, parts[0])
                    .addProperty(LANG_TAB_PREFIX + parts[0] + "." + parts[1], name);
        }
    }

    private void addFluidLangEntries(Map<String, JsonObject> byNamespace) {
        for (IFluidBuilder builder : contentService.getRegisteredFluids()) {
            String[] parts = LangText.parseId(builder.getId());
            String id = parts[1];
            String name = builder.getDisplayName() != null && !builder.getDisplayName().isBlank()
                    ? LangText.stripEmojis(builder.getDisplayName())
                    : LangText.capitalize(id.replace("_fluid", "")) + " Liquid";
            String bucketName = LangText.lower(name).contains("bucket") ? name : name + " Bucket";
            JsonObject lang = langFor(byNamespace, parts[0]);
            lang.addProperty(LANG_FLUID_PREFIX + parts[0] + "." + id, name);
            lang.addProperty(LANG_FLUID_TYPE_PREFIX + parts[0] + "." + id, name);
            lang.addProperty(LANG_ITEM_PREFIX + parts[0] + "." + id + BUCKET_SUFFIX, bucketName);
            lang.addProperty(LANG_ITEM_PREFIX + parts[0] + "." + id.replace("_fluid", "") + BUCKET_SUFFIX,
                    bucketName);
            lang.addProperty(LANG_BLOCK_PREFIX + parts[0] + "." + id + "_block", name + " Block");
        }
    }

    private void addEntityLangEntries(Map<String, JsonObject> byNamespace) {
        for (IEntityBuilder builder : contentService.getRegisteredEntities()) {
            String[] parts = LangText.parseId(builder.getId());
            String name = LangText.capitalize(parts[1]);
            JsonObject lang = langFor(byNamespace, parts[0]);
            lang.addProperty(LANG_ENTITY_PREFIX + parts[0] + "." + parts[1], name);
            if (builder.hasSpawnEgg()) {
                lang.addProperty(LANG_ITEM_PREFIX + parts[0] + "." + parts[1] + "_spawn_egg",
                        name + " Spawn Egg");
            }
        }
    }
}

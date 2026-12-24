package com.luatweaker.common.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.luatweaker.api.content.IDatapackService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Map;

/**
 * Writes generated language entries into {@code assets/<namespace>/lang/en_us.json},
 * merging with any existing virtual or physical language file (existing keys win).
 */
final class LangFileMerger {

    private static final String LANG_FILE_TAIL = "/lang/en_us.json";

    private final File luaDir;
    private final IDatapackService datapackService;

    LangFileMerger(@NotNull File luaDir, @NotNull IDatapackService datapackService) {
        this.luaDir = luaDir;
        this.datapackService = datapackService;
    }

    void writeMergedLangFile(String namespace, JsonObject generated) {
        String key = ContentAssetPaths.ASSETS_PREFIX + namespace + LANG_FILE_TAIL;
        JsonObject existing = readExistingLang(key);
        if (existing != null) {
            for (Map.Entry<String, JsonElement> entry : existing.entrySet()) {
                generated.add(entry.getKey(), entry.getValue());
            }
        }
        datapackService.addData(key, ContentAssetPaths.GSON.toJson(generated));
    }

    @Nullable
    private JsonObject readExistingLang(String key) {
        String text = datapackService.getData(key);
        if (text == null) {
            text = ContentAssetPaths.readPhysicalAsset(luaDir, key);
        }
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                warnInvalidLang(key, "root must be a JSON object");
                return null;
            }
            return parsed.getAsJsonObject();
        } catch (JsonParseException e) {
            warnInvalidLang(key, e.getMessage());
            return null;
        }
    }

    private static void warnInvalidLang(String key, String reason) {
        LuaTweakerLog.get().warn(LogStage.SYSTEM,
                "[LuaAssetsLangGenerator] Ignoring malformed language file '" + key + "': " + reason);
    }
}

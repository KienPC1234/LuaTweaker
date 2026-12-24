package com.luatweaker.content;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Merges tag values in memory so repeated {@code addTag} calls do not re-parse and
 * re-serialize the whole tag JSON on every entry. The cache is invalidated whenever the
 * owning virtual file is replaced or removed through another primitive.
 */
final class DatapackTagMerger {

    private static final Gson GSON = new Gson();
    private static final String TAG_VALUES_KEY = "values";
    private static final String TAG_REPLACE_KEY = "replace";

    private final Map<String, Set<String>> cache = new ConcurrentHashMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    String merge(String key, String existingContent, List<String> values) {
        lock.lock();
        try {
            Set<String> merged = new LinkedHashSet<>();
            Set<String> cached = cache.get(key);
            if (cached != null) {
                merged.addAll(cached);
            } else if (existingContent != null) {
                merged.addAll(readTagValues(key, existingContent));
            }
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    merged.add(value);
                }
            }
            cache.put(key, merged);
            return render(merged);
        } finally {
            lock.unlock();
        }
    }

    void invalidate(String key) {
        cache.remove(key);
    }

    void clear() {
        cache.clear();
    }

    private static List<String> readTagValues(String key, String existing) {
        JsonObject json = parseTagObject(key, existing);
        JsonElement raw = json.get(TAG_VALUES_KEY);
        if (raw == null) {
            return List.of();
        }
        if (!raw.isJsonArray()) {
            throw new IllegalArgumentException(
                    "Existing tag JSON for '" + key + "' has a non-array 'values' field");
        }
        return toStringList(raw.getAsJsonArray());
    }

    private static JsonObject parseTagObject(String key, String existing) {
        try {
            JsonElement parsed = JsonParser.parseString(existing);
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException(
                        "Existing tag JSON for '" + key + "' must be a JSON object");
            }
            return parsed.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new IllegalArgumentException(
                    "Existing tag JSON for '" + key + "' is invalid: " + e.getMessage(), e);
        }
    }

    private static List<String> toStringList(JsonArray array) {
        List<String> out = new ArrayList<>();
        for (JsonElement element : array) {
            if (element.isJsonPrimitive()) {
                out.add(element.getAsString());
            }
        }
        return out;
    }

    private static String render(Set<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(value);
        }
        JsonObject json = new JsonObject();
        json.addProperty(TAG_REPLACE_KEY, false);
        json.add(TAG_VALUES_KEY, array);
        return GSON.toJson(json);
    }
}

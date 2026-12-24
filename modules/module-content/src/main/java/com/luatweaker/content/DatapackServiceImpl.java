package com.luatweaker.content;

import com.luatweaker.api.content.IDatapackService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * In-memory (virtual) DataPack/ResourcePack service.
 *
 * <p>Stores all Lua-registered data in sorted concurrent maps keyed by the canonical
 * "virtual path" ({@code data/<namespace>/<path>} or {@code assets/<namespace>/<path>}).
 * No files are ever written to disk. Text entries (JSON, mcfunction) and raw binary
 * entries (PNG, OGG, NBT) are served verbatim by the virtual pack.
 */
public class DatapackServiceImpl implements IDatapackService {

    private static final String JSON_SUFFIX = ".json";

    /**
     * Key format: {@code data/<namespace>/<path>} or {@code assets/<namespace>/<path>}.
     * Sorted maps make {@link #listData(String)} and {@link #listNamespaces(String)}
     * prefix-bounded instead of full-map scans.
     */
    private final ConcurrentNavigableMap<String, String> virtualFiles = new ConcurrentSkipListMap<>();
    private final ConcurrentNavigableMap<String, byte[]> binaryFiles = new ConcurrentSkipListMap<>();
    private final DatapackTagMerger tagMerger = new DatapackTagMerger();

    @Override
    public void addJsonRecipe(String recipeId, String jsonContent) {
        String[] parts = DatapackKeys.parseResourceLocation(recipeId, "recipeId");
        putText(DatapackKeys.DATA_PREFIX + parts[0] + "/recipe/" + parts[1] + JSON_SUFFIX,
                DatapackKeys.requireContent("addJsonRecipe", jsonContent));
    }

    @Override
    public void addLootTable(String path, String jsonContent) {
        String[] parts = DatapackKeys.parseResourceLocation(path, "loot table path");
        putText(DatapackKeys.DATA_PREFIX + parts[0] + "/loot_table/" + parts[1] + JSON_SUFFIX,
                DatapackKeys.requireContent("addLootTable", jsonContent));
    }

    @Override
    public void addAdvancement(String path, String jsonContent) {
        String[] parts = DatapackKeys.parseResourceLocation(path, "advancement path");
        putText(DatapackKeys.DATA_PREFIX + parts[0] + "/advancement/" + parts[1] + JSON_SUFFIX,
                DatapackKeys.requireContent("addAdvancement", jsonContent));
    }

    @Override
    public void addFunction(String path, String commands) {
        String[] parts = DatapackKeys.parseResourceLocation(path, "function path");
        putText(DatapackKeys.DATA_PREFIX + parts[0] + "/function/" + parts[1] + ".mcfunction",
                DatapackKeys.requireContent("addFunction", commands));
    }

    @Override
    public void addData(String relPath, String jsonContent) {
        putText(DatapackKeys.canonicalKey(relPath),
                DatapackKeys.requireContent("addData", jsonContent));
    }

    @Override
    public void addBinaryData(String relPath, byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("addBinaryData requires non-null bytes");
        }
        String key = DatapackKeys.canonicalKey(relPath);
        binaryFiles.put(key, bytes);
        virtualFiles.remove(key);
        tagMerger.invalidate(key);
    }

    @Override
    public void addTag(String tagType, String tagId, List<String> values) {
        if (tagType == null || tagId == null || values == null || values.isEmpty()) {
            return;
        }
        String type = DatapackKeys.requireTagType(tagType);
        String[] parts = DatapackKeys.parseResourceLocation(tagId, "tagId");
        String key = DatapackKeys.DATA_PREFIX + parts[0] + "/tags/" + type + "/" + parts[1] + JSON_SUFFIX;
        String merged = tagMerger.merge(key, virtualFiles.get(key), values);
        virtualFiles.put(key, merged);
        binaryFiles.remove(key);
    }

    private void putText(String key, String content) {
        virtualFiles.put(key, content);
        binaryFiles.remove(key);
        tagMerger.invalidate(key);
    }

    @Override
    public Map<String, String> getVirtualFiles() {
        return Collections.unmodifiableMap(virtualFiles);
    }

    @Override
    public Map<String, byte[]> getBinaryFiles() {
        return Collections.unmodifiableMap(binaryFiles);
    }

    @Override
    public boolean hasData(@NotNull String relPath) {
        String key = DatapackKeys.canonicalKey(relPath);
        return virtualFiles.containsKey(key) || binaryFiles.containsKey(key);
    }

    @Override
    @Nullable
    public String getData(@NotNull String relPath) {
        return virtualFiles.get(DatapackKeys.canonicalKey(relPath));
    }

    @Override
    public boolean removeData(@NotNull String relPath) {
        String key = DatapackKeys.canonicalKey(relPath);
        tagMerger.invalidate(key);
        boolean removedText = virtualFiles.remove(key) != null;
        boolean removedBinary = binaryFiles.remove(key) != null;
        return removedText || removedBinary;
    }

    @Override
    @NotNull
    public List<String> listData(@NotNull String prefix) {
        String normalized = DatapackKeys.stripSlashes(prefix == null ? "" : prefix);
        Set<String> sorted = new TreeSet<>();
        DatapackKeys.collectMatchingKeys(virtualFiles, normalized, sorted);
        DatapackKeys.collectMatchingKeys(binaryFiles, normalized, sorted);
        return new ArrayList<>(sorted);
    }

    @Override
    @NotNull
    public List<String> listNamespaces(@NotNull String packDir) {
        String dir = DatapackKeys.stripSlashes(packDir == null ? "" : packDir);
        while (dir.endsWith("/")) {
            dir = dir.substring(0, dir.length() - 1);
        }
        Set<String> namespaces = new TreeSet<>();
        if (!"data".equals(dir) && !"assets".equals(dir)) {
            return new ArrayList<>(namespaces);
        }
        String prefix = dir + "/";
        Set<String> keys = new TreeSet<>();
        DatapackKeys.collectMatchingKeys(virtualFiles, prefix, keys);
        DatapackKeys.collectMatchingKeys(binaryFiles, prefix, keys);
        for (String key : keys) {
            String rest = key.substring(prefix.length());
            int slash = rest.indexOf('/');
            if (slash > 0) {
                namespaces.add(rest.substring(0, slash));
            }
        }
        return new ArrayList<>(namespaces);
    }

    @Override
    public void clear() {
        virtualFiles.clear();
        binaryFiles.clear();
        tagMerger.clear();
    }
}

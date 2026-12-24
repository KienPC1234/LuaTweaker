package com.luatweaker.content;

import java.util.NavigableMap;
import java.util.Set;
import java.util.regex.Pattern;

/** Path/key validation and prefix-scan helpers for {@link DatapackServiceImpl}. */
final class DatapackKeys {

    static final String DATA_PREFIX = "data/";
    static final String ASSETS_PREFIX = "assets/";

    private static final String DEFAULT_NAMESPACE = "luatweaker";
    private static final Pattern NAMESPACE_PATTERN = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH_PATTERN = Pattern.compile("[a-z0-9/._-]+");
    private static final Pattern TAG_TYPE_PATTERN = Pattern.compile("[a-z0-9_/.-]+");

    private DatapackKeys() {
    }

    /** Canonical virtual key ({@code data/<ns>/<path>} or {@code assets/<ns>/<path>}). */
    static String canonicalKey(String relPath) {
        if (relPath == null || relPath.isBlank()) {
            throw new IllegalArgumentException("relPath must not be blank (e.g. 'mymod/recipe/iron.json')");
        }
        String normalized = stripSlashes(relPath);
        if (normalized.isEmpty() || normalized.contains("..")) {
            throw new IllegalArgumentException("relPath must not contain path traversal, got: " + relPath);
        }
        if (normalized.startsWith(DATA_PREFIX) || normalized.startsWith(ASSETS_PREFIX)) {
            return normalized;
        }
        return DATA_PREFIX + normalized;
    }

    /** Trims whitespace, normalizes separators, and drops leading slashes. */
    static String stripSlashes(String raw) {
        String normalized = raw.strip().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    /**
     * Parses and validates {@code "namespace:path"} (namespace defaults to {@code luatweaker}).
     * Rejects blank paths, traversal segments and characters Minecraft would reject.
     */
    static String[] parseResourceLocation(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        int colon = raw.indexOf(':');
        String namespace = colon >= 0 ? raw.substring(0, colon) : DEFAULT_NAMESPACE;
        String path = colon >= 0 ? raw.substring(colon + 1) : raw;
        validateNamespace(namespace, raw, label);
        validatePath(path, raw, label);
        return new String[]{namespace, path};
    }

    private static void validateNamespace(String namespace, String raw, String label) {
        if (!NAMESPACE_PATTERN.matcher(namespace).matches()) {
            throw new IllegalArgumentException(label + " has invalid namespace '" + namespace + "' in: " + raw);
        }
    }

    private static void validatePath(String path, String raw, String label) {
        if (!PATH_PATTERN.matcher(path).matches()) {
            throw new IllegalArgumentException(label + " has invalid path '" + path + "' in: " + raw);
        }
        if (path.contains("..") || path.startsWith("/") || path.endsWith("/")) {
            throw new IllegalArgumentException(label + " has invalid path '" + path + "' in: " + raw);
        }
    }

    static String requireTagType(String tagType) {
        if (!TAG_TYPE_PATTERN.matcher(tagType).matches() || tagType.contains("..")) {
            throw new IllegalArgumentException("addTag has invalid tagType '" + tagType + "'");
        }
        return tagType;
    }

    static String requireContent(String method, String content) {
        if (content == null) {
            throw new IllegalArgumentException(method + " requires non-null content");
        }
        return content;
    }

    static void collectMatchingKeys(NavigableMap<String, ?> source, String prefix, Set<String> out) {
        if (prefix.isEmpty()) {
            out.addAll(source.keySet());
            return;
        }
        for (String key : source.tailMap(prefix).keySet()) {
            if (!key.startsWith(prefix)) {
                break;
            }
            out.add(key);
        }
    }
}

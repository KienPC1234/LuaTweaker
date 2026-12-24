package com.luatweaker.worldgen;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;

/** Low-level JSON string/file-id helpers shared by the worldgen builders. */
final class WorldgenJsonText {

    private WorldgenJsonText() {
    }

    /** Escapes a value inserted inside a hand-built JSON string literal. */
    static @NotNull String escapeJson(@NotNull String raw) {
        return raw.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Normalizes a resource-location / feature id into a safe datapack filename stem. */
    static @NotNull String sanitizeFileId(@NotNull String id) {
        return id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }

    /** Appends comma-separated JSON string literals (without surrounding brackets). */
    static void appendStringList(@NotNull StringBuilder target, @NotNull List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                target.append(',');
            }
            target.append('"').append(escapeJson(values.get(i))).append('"');
        }
    }

    /** Renders a JSON array of escaped strings. */
    static @NotNull String biomeSelector(@NotNull List<String> biomes) {
        StringBuilder list = new StringBuilder("[");
        appendStringList(list, biomes);
        return list.append(']').toString();
    }
}

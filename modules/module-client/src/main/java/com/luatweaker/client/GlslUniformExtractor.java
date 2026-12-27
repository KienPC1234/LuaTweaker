package com.luatweaker.client;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts user-declared GLSL uniforms from a fragment shader body so the
 * generated Minecraft {@code program/*.json} descriptor binds every active
 * scalar and vector uniform location in {@code EffectInstance}.
 */
final class GlslUniformExtractor {

    private static final Pattern UNIFORM_DECL = Pattern.compile(
            "\\buniform\\s+(?:(?:highp|mediump|lowp)\\s+)?"
                    + "(float|int|bool|vec2|vec3|vec4|ivec2|ivec3|ivec4)\\s+"
                    + "([^;]+);");

    private static final Pattern IDENTIFIER = Pattern.compile(
            "^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*(?:\\[[^\\]]*\\])?\\s*(?:=.*)?$");

    private static final Set<String> ENGINE_UNIFORMS = Set.of(
            "DiffuseSampler", "ProjMat", "InSize", "OutSize", "ScreenSize", "Time");

    private GlslUniformExtractor() {
    }

    static @NotNull List<String> extractJsonEntries(@NotNull String source) {
        String[] maskedLines = GlslCommentMasker.mask(source.split("\n", -1));
        String masked = String.join("\n", maskedLines);
        Matcher matcher = UNIFORM_DECL.matcher(masked);
        Set<String> seen = new HashSet<>(ENGINE_UNIFORMS);
        List<String> entries = new ArrayList<>();
        while (matcher.find()) {
            String glslType = matcher.group(1);
            String declarators = matcher.group(2);
            for (String part : declarators.split(",")) {
                Matcher idMatcher = IDENTIFIER.matcher(part);
                if (idMatcher.matches()) {
                    String name = idMatcher.group(1);
                    if (seen.add(name)) {
                        entries.add(toJsonEntry(name, glslType));
                    }
                }
            }
        }
        return entries;
    }

    private static final Map<String, String> TYPE_TEMPLATES = Map.of(
            "float", "float|1|0.0",
            "vec2", "float|2|0.0, 0.0",
            "vec3", "float|3|0.0, 0.0, 0.0",
            "vec4", "float|4|0.0, 0.0, 0.0, 0.0",
            "int", "int|1|0",
            "bool", "int|1|0",
            "ivec2", "int|2|0, 0",
            "ivec3", "int|3|0, 0, 0",
            "ivec4", "int|4|0, 0, 0, 0");

    private static String toJsonEntry(String name, String glslType) {
        String[] spec = TYPE_TEMPLATES.getOrDefault(glslType, "float|1|0.0").split("\\|");
        return "{\"name\": \"" + name + "\", \"type\": \"" + spec[0]
                + "\", \"count\": " + spec[1] + ", \"values\": [" + spec[2] + "]}";
    }
}

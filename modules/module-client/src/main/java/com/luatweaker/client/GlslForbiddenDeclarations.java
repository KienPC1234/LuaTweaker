package com.luatweaker.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rejects declarations that the engine already injects. Each check names the exact fix so
 * the author can edit the body without reading engine source.
 */
final class GlslForbiddenDeclarations {

    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("^\\s*#\\s*version\\b");
    private static final Pattern UNIFORM_SAMPLER = Pattern.compile(
            "\\buniform\\s+(?:(?:highp|mediump|lowp)\\s+)?sampler2D\\b");
    private static final Pattern TEXCOORD_INPUT = Pattern.compile(
            "\\bin\\s+(?:(?:highp|mediump|lowp)\\s+)?vec2\\s+texCoord\\b");
    private static final Pattern FRAG_COLOR_OUTPUT = Pattern.compile(
            "\\bout\\s+(?:(?:highp|mediump|lowp)\\s+)?vec4\\s+fragColor\\b");

    private GlslForbiddenDeclarations() {}

    static void check(String passId, int lineNo, String line) {
        if (VERSION_DIRECTIVE.matcher(line).find()) {
            GlslLintSupport.fail(passId, lineNo,
                    "must NOT declare '#version' — the engine injects it. Write the body only.");
        }
    }

    static void checkFullSource(String passId, String... maskedLines) {
        String full = String.join("\n", maskedLines);
        checkPattern(passId, full, UNIFORM_SAMPLER,
                "must NOT declare 'uniform sampler2D' — the engine declares DiffuseSampler."
                        + " Use it, don't redeclare it.");
        checkPattern(passId, full, TEXCOORD_INPUT,
                "must NOT declare 'in vec2 texCoord' — the engine declares it."
                        + " Use it, don't redeclare it.");
        checkPattern(passId, full, FRAG_COLOR_OUTPUT,
                "must NOT declare 'out vec4 fragColor' — the engine declares it."
                        + " Write to it, don't redeclare it.");
    }

    private static void checkPattern(String passId, String full, Pattern pattern, String message) {
        Matcher matcher = pattern.matcher(full);
        if (matcher.find()) {
            int lineNo = lineNumberAt(full, matcher.start());
            GlslLintSupport.fail(passId, lineNo, message);
        }
    }

    private static final char NEWLINE = '\n';

    private static int lineNumberAt(String text, int index) {
        int line = 1;
        for (int i = 0; i < index && i < text.length(); i++) {
            if (text.charAt(i) == NEWLINE) {
                line++;
            }
        }
        return line;
    }
}

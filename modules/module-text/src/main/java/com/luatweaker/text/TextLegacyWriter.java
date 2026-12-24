package com.luatweaker.text;

import com.luatweaker.api.text.TextSpec;
import com.luatweaker.api.text.TextStyle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Legacy section-sign serializer for {@code Text:ToLegacy}.
 *
 * <p>Legacy {@code §} formatting is stateful, so every child starts with a reset
 * followed by its fully inherited style; otherwise a parent's bold/color leaks into
 * children that override it and a sibling keeps the previous sibling's color.</p>
 */
final class TextLegacyWriter {

    private static final String RESET = "\u00a7r";

    private TextLegacyWriter() {
    }

    static String write(TextSpec node) {
        StringBuilder builder = new StringBuilder();
        append(builder, node, TextStyle.EMPTY, false);
        return builder.append(RESET).toString();
    }

    private static void append(StringBuilder builder, TextSpec node, TextStyle inherited,
                               boolean resetBefore) {
        TextStyle style = merge(inherited, node.style());
        if (resetBefore) {
            builder.append(RESET);
        }
        appendStyle(builder, style);
        builder.append(node.text());
        appendChildren(builder, node.children(), style);
    }

    private static void appendChildren(StringBuilder builder, List<TextSpec> children, TextStyle parentStyle) {
        for (TextSpec child : children) {
            append(builder, child, parentStyle, true);
        }
    }

    /** Resolves a child style against its parent (null fields inherit, explicit false overrides). */
    private static TextStyle merge(@NotNull TextStyle parent, @NotNull TextStyle child) {
        return new TextStyle(
                coalesce(child.color(), parent.color()),
                coalesce(child.bold(), parent.bold()),
                coalesce(child.italic(), parent.italic()),
                coalesce(child.underline(), parent.underline()),
                coalesce(child.strikethrough(), parent.strikethrough()),
                coalesce(child.obfuscated(), parent.obfuscated()),
                coalesce(child.font(), parent.font()),
                coalesce(child.insertion(), parent.insertion()),
                coalesce(child.click(), parent.click()),
                coalesce(child.hover(), parent.hover()));
    }

    private static <T> T coalesce(@Nullable T first, @Nullable T second) {
        return first != null ? first : second;
    }

    private static void appendStyle(StringBuilder builder, TextStyle style) {
        if (style.color() != null) {
            builder.append("\u00a7x");
            String hex = style.color().substring(1).toUpperCase(Locale.ROOT);
            for (int i = 0; i < hex.length(); i++) {
                builder.append('\u00a7').append(hex.charAt(i));
            }
        }
        appendFlag(builder, 'l', style.bold());
        appendFlag(builder, 'o', style.italic());
        appendFlag(builder, 'n', style.underline());
        appendFlag(builder, 'm', style.strikethrough());
        appendFlag(builder, 'k', style.obfuscated());
    }

    private static void appendFlag(StringBuilder builder, char code, @Nullable Boolean value) {
        if (Boolean.TRUE.equals(value)) {
            builder.append('\u00a7').append(code);
        }
    }
}

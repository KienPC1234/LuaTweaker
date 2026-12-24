package com.luatweaker.common.command;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Shared tab-completion helpers for core and Lua-registered commands.
 *
 * <p>A command argument is a greedy string, so the Brigadier suggestion range
 * spans the whole argument tail. Suggestions returned by a command replace only
 * the token currently being typed (the text after the last whitespace), which
 * keeps earlier arguments such as {@code /shop buy} intact.</p>
 */
public final class CommandSuggestionSupport {

    private CommandSuggestionSupport() {
    }

    /** Whitespace-separated words in the typed tail (empty for a blank tail). */
    public static @NotNull List<String> tokens(@Nullable String typedTail) {
        if (typedTail == null) {
            return List.of();
        }
        String trimmed = typedTail.trim();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        return List.of(trimmed.split("\\s+"));
    }

    /** Zero-based index of the argument being completed (trailing space starts the next one). */
    public static int completingIndex(@Nullable String typedTail) {
        if (typedTail == null || typedTail.isBlank()) {
            return 0;
        }
        List<String> tokens = tokens(typedTail);
        return endsWithWhitespace(typedTail) ? tokens.size() : tokens.size() - 1;
    }

    /** The partial token currently under the cursor; empty after trailing whitespace. */
    public static @NotNull String currentToken(@Nullable String typedTail) {
        if (typedTail == null || typedTail.isEmpty()
                || Character.isWhitespace(typedTail.charAt(typedTail.length() - 1))) {
            return "";
        }
        int start = typedTail.length();
        while (start > 0 && !Character.isWhitespace(typedTail.charAt(start - 1))) {
            start--;
        }
        return typedTail.substring(start);
    }

    /**
     * Applies candidate completions to the token currently being typed, filtering
     * case-insensitively by its prefix and de-duplicating the result.
     */
    public static @NotNull CompletableFuture<Suggestions> apply(
            @NotNull SuggestionsBuilder builder, @Nullable List<String> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return Suggestions.empty();
        }
        String remaining = builder.getRemaining();
        String token = currentToken(remaining);
        int tokenStart = remaining.length() - token.length();
        SuggestionsBuilder target = builder.createOffset(builder.getStart() + tokenStart);
        String lowerToken = token.toLowerCase(Locale.ROOT);
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : candidates) {
            if (raw == null) {
                continue;
            }
            String candidate = raw.trim();
            if (candidate.isEmpty() || !matchesPrefix(candidate, lowerToken) || !seen.add(candidate)) {
                continue;
            }
            target.suggest(candidate);
        }
        return target.buildFuture();
    }

    private static boolean matchesPrefix(@NotNull String candidate, @NotNull String lowerToken) {
        return lowerToken.isEmpty() || candidate.toLowerCase(Locale.ROOT).startsWith(lowerToken);
    }

    private static boolean endsWithWhitespace(@NotNull String value) {
        return Character.isWhitespace(value.charAt(value.length() - 1));
    }
}

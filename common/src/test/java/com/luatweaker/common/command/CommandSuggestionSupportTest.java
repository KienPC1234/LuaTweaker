package com.luatweaker.common.command;

import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Pins token-based completion ranges and filtering for greedy-string arguments. */
class CommandSuggestionSupportTest {

    private static final String DATA = "data";

    @Test
    void tokensAndCompletingIndexHandleTrailingWhitespace() {
        Assertions.assertAll("typed tail tokenization",
                () -> Assertions.assertEquals(List.of("dimension", "tp"),
                        CommandSuggestionSupport.tokens("dimension tp "),
                        "trailing whitespace must not add an empty token"),
                () -> Assertions.assertEquals(2, CommandSuggestionSupport.completingIndex("dimension tp "),
                        "trailing whitespace means the next argument is being completed"),
                () -> Assertions.assertEquals(1, CommandSuggestionSupport.completingIndex("dimension tp"),
                        "without trailing whitespace the last token is being completed"),
                () -> Assertions.assertEquals("", CommandSuggestionSupport.currentToken("dimension tp "),
                        "a trailing space starts an empty current token"),
                () -> Assertions.assertEquals("tp", CommandSuggestionSupport.currentToken("dimension tp"),
                        "the current token is the text after the last space"));
    }

    @Test
    void applyReplacesOnlyCurrentTokenAndFiltersPrefix() {
        SuggestionsBuilder builder = new SuggestionsBuilder("/shop buy ru", 6);
        Suggestions suggestions = CommandSuggestionSupport.apply(builder,
                List.of("ruby", "rune", "sword")).join();

        List<Suggestion> matched = suggestions.getList();
        Assertions.assertAll("completion must replace the partial token only",
                () -> Assertions.assertEquals(List.of("ruby", "rune"),
                        matched.stream().map(Suggestion::getText).toList(),
                        "only candidates matching the current token prefix must remain"),
                () -> Assertions.assertEquals(10, matched.get(0).getRange().getStart(),
                        "the replacement range must start at the partial token, not the whole tail"),
                () -> Assertions.assertEquals(12, matched.get(0).getRange().getEnd(),
                        "the replacement range must end at the cursor"));
    }

    @Test
    void applyInsertsAfterTrailingSpace() {
        SuggestionsBuilder builder = new SuggestionsBuilder("/shop buy ", 6);
        Suggestions suggestions = CommandSuggestionSupport.apply(builder, List.of("sword")).join();

        Assertions.assertAll("completion after a trailing space inserts a new token",
                () -> Assertions.assertEquals(1, suggestions.getList().size(),
                        "the candidate must be offered"),
                () -> Assertions.assertEquals(10, suggestions.getList().get(0).getRange().getStart(),
                        "the insertion point must be the cursor after the trailing space"),
                () -> Assertions.assertEquals(10, suggestions.getList().get(0).getRange().getEnd(),
                        "an empty range inserts the candidate without deleting prior args"));
    }

    @Test
    void applyDeduplicatesAndSkipsBlankCandidates() {
        SuggestionsBuilder builder = new SuggestionsBuilder("da", 0);
        Suggestions suggestions = CommandSuggestionSupport.apply(builder,
                List.of(DATA, DATA, "  ", "")).join();

        Assertions.assertEquals(List.of(DATA),
                suggestions.getList().stream().map(Suggestion::getText).toList(),
                "duplicate and blank candidates must be collapsed");
    }

    @Test
    void applyMatchesPrefixCaseInsensitively() {
        SuggestionsBuilder builder = new SuggestionsBuilder("D", 0);
        Suggestions suggestions = CommandSuggestionSupport.apply(builder, List.of("Data")).join();

        Assertions.assertEquals(List.of("Data"),
                suggestions.getList().stream().map(Suggestion::getText).toList(),
                "prefix matching must ignore case");
    }

    @Test
    void applyReturnsEmptyWhenNoCandidateMatches() {
        SuggestionsBuilder builder = new SuggestionsBuilder("x", 0);
        Suggestions suggestions = CommandSuggestionSupport.apply(builder, List.of(DATA)).join();

        Assertions.assertTrue(suggestions.isEmpty(),
                "no matching candidate must produce an empty suggestion list");
    }
}

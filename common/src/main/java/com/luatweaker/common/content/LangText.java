package com.luatweaker.common.content;

import java.util.Locale;

/** Pure display-name/id helpers shared by language generation. */
final class LangText {

    private static final String DEFAULT_NAMESPACE = "luatweaker";

    private LangText() {
    }

    static String stripEmojis(String text) {
        if (text == null) { return ""; }
        return text.replaceAll("[\uD83C-\uDBFF\uDC00-\uDFFF\u2600-\u27BF]", "").trim();
    }

    static String capitalize(String str) {
        if (str == null || str.isBlank()) { return ""; }
        String[] words = str.replace("_", " ").split(" ");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (!word.isBlank()) {
                sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
            }
        }
        return sb.toString().trim();
    }

    static String[] parseId(String raw) {
        int colon = raw.indexOf(':');
        if (colon > 0 && colon < raw.length() - 1) {
            return new String[]{raw.substring(0, colon), raw.substring(colon + 1)};
        }
        return new String[]{DEFAULT_NAMESPACE, raw};
    }

    static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}

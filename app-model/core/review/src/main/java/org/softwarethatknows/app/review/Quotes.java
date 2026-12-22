package org.softwarethatknows.app.review;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

// A quote of a source (prov:value) and the Markdown document it comes from. A quote leaves out the
// Markdown (bold, code, list numbers, table bars) and the references in brackets, such as "(BR-002)",
// and it marks a gap with "[...]". So both texts are compared after the same normalization, and a
// quote is a list of fragments that each must be in the document.
final class Quotes {

    private static final Pattern BLOCK_MARK = Pattern.compile("^\\s*(?:#{1,6}\\s+|>\\s?|[-*]\\s+|\\d+\\.\\s+)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)]*\\)");
    private static final Pattern REFERENCE = Pattern.compile("\\s*\\((?:(?:UC-\\d+\\s+)?[A-Z]{1,4}-\\d+(?:,\\s*)?)+\\)");
    private static final Pattern GAP = Pattern.compile("\\s*(?:\\[\\.\\.\\.\\]|\\[…\\]|…)\\s*");
    // A block shorter than this does not count as a part of a longer quote ("1.", "Flow:").
    private static final int SHORTEST_BLOCK = 12;

    private Quotes() {}

    static String normalize(String text) {
        var lines = text.replace("\r", "").lines()
                .map(line -> BLOCK_MARK.matcher(line).replaceFirst(""))
                .map(line -> line.replace('|', ' '))
                .toList();
        var joined = LINK.matcher(String.join(" ", lines)).replaceAll("$1")
                .replace("**", "")
                .replace("`", "")
                .replaceAll("(?<![\\w])_|_(?![\\w])", "")
                .replace('“', '"').replace('”', '"').replace('‘', '\'').replace('’', '\'');
        return REFERENCE.matcher(joined).replaceAll("").replaceAll("\\s+", " ").strip();
    }

    static List<String> fragments(String quote) {
        return Arrays.stream(GAP.split(quote)).map(Quotes::normalize).filter(f -> !f.isEmpty()).toList();
    }

    // Every fragment of the quote is in the document.
    static boolean found(String document, String quote) {
        var text = normalize(document);
        return fragments(quote).stream().allMatch(text::contains);
    }

    // A block of the document (a paragraph, a list item, a heading) is a part of the quote, or holds it.
    static boolean partOf(String block, List<String> fragments) {
        var text = normalize(block);
        if (text.isEmpty()) return false;
        return fragments.stream().anyMatch(f -> text.contains(f) || (text.length() >= SHORTEST_BLOCK && f.contains(text)));
    }
}

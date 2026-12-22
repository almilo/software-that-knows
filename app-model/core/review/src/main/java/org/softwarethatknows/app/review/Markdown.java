package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.review.Html.esc;

import java.util.ArrayList;
import java.util.function.Function;
import java.util.regex.Pattern;

// A small part of Markdown as HTML, enough for the documents: headings, lists, paragraphs, bold, code.
final class Markdown {

    private Markdown() {}

    // The attributes of each block (a paragraph, a list item, a heading) come from its text.
    static String html(String text, Function<String, String> attributes) {
        var html = new StringBuilder();
        String list = null;
        var paragraph = new ArrayList<String>();
        for (var line : (text + "\n").lines().toList()) {
            var heading = Pattern.compile("^(#{1,6})\\s+(.*)").matcher(line);
            var bullet = Pattern.compile("^\\s*[-*]\\s+(.*)").matcher(line);
            var number = Pattern.compile("^\\s*\\d+\\.\\s+(.*)").matcher(line);
            String kind = bullet.matches() ? "ul" : number.matches() ? "ol" : null;
            if (heading.matches() || kind != null || line.isBlank()) {
                if (!paragraph.isEmpty()) {
                    html.append("<p").append(attributes.apply(String.join(" ", paragraph))).append(">")
                            .append(String.join("<br>", paragraph.stream().map(Markdown::inline).toList())).append("</p>");
                    paragraph.clear();
                }
                if (list != null && !list.equals(kind)) {
                    html.append("</").append(list).append(">");
                    list = null;
                }
            }
            if (heading.matches()) {
                var level = Math.min(heading.group(1).length() + 2, 6);
                html.append("<h").append(level).append(attributes.apply(heading.group(2))).append(">").append(inline(heading.group(2))).append("</h").append(level).append(">");
            } else if (kind != null) {
                if (list == null) html.append("<").append(list = kind).append(">");
                var item = (bullet.matches() ? bullet : number).group(1);
                html.append("<li").append(attributes.apply(item)).append(">").append(inline(item)).append("</li>");
            } else if (!line.isBlank()) paragraph.add(line.strip());
        }
        if (list != null) html.append("</").append(list).append(">");
        return html.toString();
    }

    static String inline(String text) {
        return esc(text).replaceAll("\\*\\*(.+?)\\*\\*", "<strong>$1</strong>")
                .replaceAll("`(.+?)`", "<code>$1</code>")
                .replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1")
                .replaceAll("(?<![\\w])_(.+?)_(?![\\w])", "<em>$1</em>");
    }
}

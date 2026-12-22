package org.softwarethatknows.app.review;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

// The table of a glossary: groups of rows, each with a term and what the columns say about it. It scrolls
// in its own frame, below its header row. A narrow page has neither: each cell has the name of its column (data-column).
final class GlossaryTable {

    record Cell(String html, String style) {}

    private GlossaryTable() {}

    static String html(List<String> columns, Map<String, List<List<Cell>>> groups) {
        return "<div class=\"frame\" tabindex=\"0\"><table class=\"glossary\"><thead><tr>" + columns.stream().map(column -> "<th scope=\"col\">" + column + "</th>").collect(Collectors.joining()) + "</tr></thead>\n"
                + groups.entrySet().stream().filter(group -> !group.getValue().isEmpty())
                        .map(group -> "<tbody><tr class=\"group\"><th scope=\"rowgroup\" colspan=\"" + columns.size() + "\">" + group.getKey() + "</th></tr>\n"
                                + group.getValue().stream().map(row -> row(columns, row)).collect(Collectors.joining()) + "</tbody>\n")
                        .collect(Collectors.joining()) + "</table></div>\n";
    }

    private static String row(List<String> columns, List<Cell> cells) {
        return "<tr><th scope=\"row\">" + cells.getFirst().html() + "</th>" + IntStream.range(1, cells.size())
                .mapToObj(i -> "<td class=\"" + cells.get(i).style() + "\" data-column=\"" + columns.get(i) + "\">" + cells.get(i).html() + "</td>")
                .collect(Collectors.joining()) + "</tr>\n";
    }
}

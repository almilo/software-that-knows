package org.softwarethatknows.app.springvaadin;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.softwarethatknows.app.relational.ApplicationReader;
import org.softwarethatknows.app.relational.SqlTranslator;

// An SQL text of the translator for jOOQ: "?" in the place of each parameter, and the Java variables with the values.
record Sql(String text, List<String> variables) {

    static Sql of(String sql) {
        var bound = ApplicationReader.bind(sql, _ -> "?");
        return new Sql(bound.text(), bound.parameters().stream()
                .map(name -> name.equals(SqlTranslator.THIS) ? "target" : name.substring(1)).toList());
    }

    // The arguments of a method of jOOQ that takes an SQL text and its values.
    String arguments() {
        return Stream.concat(Stream.of("\"" + Templates.escape(text) + "\""), variables.stream()).collect(Collectors.joining(", "));
    }
}

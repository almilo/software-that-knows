package org.softwarethatknows.app.springvaadin;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.softwarethatknows.app.relational.SqlTranslator;

// An SQL text of the translator for jOOQ: "?" in the place of each parameter, and the Java variables with the values.
record Sql(String text, List<String> variables) {

    private static final Pattern PARAMETER = Pattern.compile(
            String.join("|", SqlTranslator.THIS, SqlTranslator.ACCOUNT, SqlTranslator.ROLE_PARAMETER, SqlTranslator.NOW));

    static Sql of(String sql) {
        var variables = PARAMETER.matcher(sql).results().map(MatchResult::group)
                .map(name -> name.equals(SqlTranslator.THIS) ? "target" : name.substring(1)).toList();
        return new Sql(PARAMETER.matcher(sql).replaceAll("?"), variables);
    }

    // The arguments of a method of jOOQ that takes an SQL text and its values.
    String arguments() {
        return Stream.concat(Stream.of("\"" + Templates.escape(text) + "\""), variables.stream()).collect(Collectors.joining(", "));
    }
}

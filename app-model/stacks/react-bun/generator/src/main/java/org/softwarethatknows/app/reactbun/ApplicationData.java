package org.softwarethatknows.app.reactbun;

import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.relational.ApplicationReader;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.ScenarioReader;
import org.softwarethatknows.app.relational.Slice;
import org.softwarethatknows.app.relational.SqlTranslator;
import org.softwarethatknows.app.relational.Unsupported;

// The application as the runtime reads it: the records are the types of src/application.ts.
final class ApplicationData {

    record Application(String title, SignIn signIn, List<View> views, List<Action> actions, List<Invariant> invariants) {}

    // query: the id, the name, the password (a hash) and the role of the account with a name.
    record SignIn(String table, String passwordColumn, Query query) {}

    // The values of $1, $2, ... are those of the parameters.
    record Query(String text, List<String> parameters) {}

    record View(String name, String label, String route, List<String> roles, List<Column> columns, boolean search, Query query,
            String emptyText, String noMatchText, Optional<String> dateTimePattern, List<String> actions) {}

    record Column(String field, String header, String type) {}

    record Action(String name, String label, List<String> roles, Query found, List<Query> preconditions, List<Query> effect,
            Optional<Confirmation> confirmation) {}

    record Confirmation(String text, Optional<Query> values) {}

    record Invariant(String message, Query violations) {}

    private final Knowledge knowledge;
    private final Relational relational;
    private final ApplicationReader reader;

    ApplicationData(Knowledge knowledge, Relational relational) {
        this.knowledge = knowledge;
        this.relational = relational;
        this.reader = new ApplicationReader(relational);
    }

    Application application(Slice slice) {
        var title = Rdf.subjects(relational.model(), RDF.type, OWL.Ontology).filter(model -> model.hasProperty(ACCOUNT_CLASS)).findFirst()
                .orElseThrow(() -> new Unsupported("An application without sign-in: not generated yet"));
        return new Application(Rdf.label(title), signIn(),
                slice.views().stream().map(view -> reader.view(view, slice)).sorted(Comparator.comparingInt(ApplicationReader.View::menuOrder))
                        .map(this::view).toList(),
                slice.actions().stream().map(reader::action).sorted(Comparator.comparing(ApplicationReader.Action::name))
                        .map(ApplicationData::action).toList(),
                reader.invariants().stream().map(invariant -> new Invariant(invariant.message(), query(invariant.violations()))).toList());
    }

    private SignIn signIn() {
        var table = relational.table(knowledge.accountClass().orElseThrow());
        var name = table.column(ScenarioReader.signIn(knowledge, relational)).orElseThrow().name();
        var password = table.columns().stream().filter(column -> column.property().inModel(relational.model()).hasProperty(RDF.type, SECRET))
                .findFirst().orElseThrow(() -> new Unsupported("The accounts have no app:Secret to sign in with")).name();
        var role = table.columns().stream().filter(Relational.Column::roles).findFirst()
                .orElseThrow(() -> new Unsupported("The accounts have no role")).name();
        return new SignIn(table.name(), password, new Query("SELECT id, " + name + " AS name, " + password + " AS password, " + role
                + " AS role FROM " + table.name() + " WHERE " + name + " = $1", List.of("name")));
    }

    private View view(ApplicationReader.View view) {
        var columns = view.columns().stream().map(column -> new Column(column.field(), column.header(), type(column))).toList();
        view.dateTimePattern().filter(pattern -> pattern.replaceAll("yyyy|MM|dd|HH|mm|ss", "").matches(".*\\p{L}.*")).ifPresent(pattern -> {
            throw new Unsupported("A date and time pattern with other parts than yyyy, MM, dd, HH, mm and ss: " + pattern);
        });
        return new View(view.iri().getLocalName(), view.label(), view.route(), view.roles(), columns, view.search().isPresent(), query(list(view)),
                view.emptyText(), view.search().map(ApplicationReader.Search::noMatchText).orElse(view.emptyText()), view.dateTimePattern(),
                view.actions().stream().map(ApplicationReader.Action::name).toList());
    }

    // The rows of a view. An empty search text keeps every row. The key is the last value of the sequence, so that
    // rows with the same values keep one order.
    private String list(ApplicationReader.View view) {
        var focus = view.focus();
        var values = view.columns().stream().map(column -> value(column, reader.value(column.path(), focus)) + " AS \"" + column.field() + "\"");
        var search = view.search().map(on -> "(" + ApplicationReader.SEARCH + " = '' OR " + on.paths().stream()
                .map(path -> "strpos(lower(" + reader.value(path, focus) + "), lower(" + ApplicationReader.SEARCH + ")) > 0")
                .collect(Collectors.joining(" OR ")) + ")");
        var conditions = Stream.of(view.access(), view.state(), search).flatMap(Optional::stream).collect(Collectors.joining(" AND "));
        var keys = view.order().stream().map(key -> reader.value(key.path(), focus)
                + key.collation().map(collation -> " COLLATE " + collation).orElse("") + (key.descending() ? " DESC" : ""));
        return "SELECT " + focus.alias() + ".id, " + values.collect(Collectors.joining(", ")) + " FROM " + focus.table().source()
                + (conditions.isEmpty() ? "" : " WHERE " + conditions)
                + " ORDER BY " + Stream.concat(keys, Stream.of(focus.alias() + ".id")).collect(Collectors.joining(", "));
    }

    // A date and time goes to the client as text: it has no time zone.
    private static String value(ApplicationReader.Column column, String sql) {
        return type(column).equals("dateTime") ? "to_char(" + sql + ", 'YYYY-MM-DD\"T\"HH24:MI:SS')" : sql;
    }

    private static String type(ApplicationReader.Column column) {
        var type = column.datatype().substring(column.datatype().indexOf('#') + 1);
        return switch (type) {
            case "string" -> "text";
            case "integer", "int" -> "number";
            case "dateTime" -> type;
            default -> throw new Unsupported("A column type: " + column.datatype());
        };
    }

    private static Action action(ApplicationReader.Action action) {
        return new Action(action.name(), action.label(), action.roles(), query(action.found()),
                action.preconditions().stream().map(precondition -> query(precondition.sql())).toList(),
                action.effect().stream().map(ApplicationData::query).toList(),
                action.confirmation().map(told -> new Confirmation(told.text(), told.values().map(ApplicationData::query))));
    }

    // Each parameter has one number and a type: PostgreSQL cannot always find the type itself.
    private static Query query(String sql) {
        var names = List.copyOf(new LinkedHashSet<>(ApplicationReader.bind(sql, token -> token).parameters()));
        var bound = ApplicationReader.bind(sql, token -> "CAST($" + (names.indexOf(token) + 1) + " AS " + switch (token) {
            case SqlTranslator.THIS, SqlTranslator.ACCOUNT -> "BIGINT";
            case SqlTranslator.NOW -> "TIMESTAMP";
            default -> "TEXT";
        } + ")");
        return new Query(bound.text(), names.stream().map(token -> token.equals(SqlTranslator.THIS) ? "target" : token.substring(1)).toList());
    }
}

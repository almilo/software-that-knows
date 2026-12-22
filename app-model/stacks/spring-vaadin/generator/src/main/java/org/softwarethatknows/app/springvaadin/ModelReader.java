package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.springvaadin.Templates.escape;
import static org.softwarethatknows.app.springvaadin.Templates.lowerFirst;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import javax.lang.model.SourceVersion;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.softwarethatknows.app.relational.ApplicationReader;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.Slice;
import org.softwarethatknows.app.relational.SqlTranslator;
import org.softwarethatknows.app.relational.Unsupported;

// The views, the actions and the invariants of a model (ApplicationReader) as the templates write them:
// names of Java, and values in jOOQ.
final class ModelReader {

    // The mapping of a view to other names than those of the model.
    private static final Property JAVA_NAME = Relational.term("javaName");
    static final Property ROW_TYPE = Relational.term("rowType");
    private static final Property BASE_PACKAGE = Relational.term("basePackage");

    // value: the column in jOOQ.
    record Column(String field, String header, String type, boolean nullable, String value) {

        boolean number() {
            return type.equals("int") || type.equals("Integer");
        }

        boolean date() {
            return type.equals("LocalDateTime");
        }
    }

    // The values that a search text is compared with, in jOOQ.
    record Search(List<String> values, String noMatchText) {}

    // source: the table or view of the database, in jOOQ; access, state: the conditions of the rows.
    record View(String feature, String name, String row, String label, String route, int menuOrder, List<String> roles, String source,
            List<Column> columns, Optional<Search> search, List<String> order, Optional<Sql> access, Optional<String> state,
            String emptyText, Optional<String> dateTimePattern, List<Action> actions) {

        boolean interactive() {
            return search.isPresent() || !actions.isEmpty();
        }

        boolean offersActions() {
            return !actions.isEmpty();
        }

        boolean dates() {
            return columns.stream().anyMatch(Column::date);
        }

        boolean numbers() {
            return columns.stream().anyMatch(Column::number);
        }

        boolean nullable() {
            return columns.stream().anyMatch(Column::nullable);
        }
    }

    record Precondition(String ask, Sql sql) {}

    record Confirmation(String text, List<String> names, Optional<Sql> values) {}

    record Action(String feature, String name, String label, List<String> roles, String target, Sql found,
            List<Precondition> preconditions, List<Sql> effect, Optional<Confirmation> confirmation) {

        String method() {
            return lowerFirst(name);
        }

        boolean checked() {
            return !preconditions.isEmpty();
        }

        boolean account() {
            return binds("account");
        }

        boolean now() {
            return binds("now");
        }

        // Only the variables that the SQL reads: the build takes another one as an error.
        private boolean binds(String variable) {
            return Stream.of(Stream.of(found), preconditions.stream().map(Precondition::sql), effect.stream(),
                    confirmation.flatMap(Confirmation::values).stream()).flatMap(sqls -> sqls)
                    .anyMatch(sql -> sql.variables().contains(variable));
        }
    }

    private final Relational relational;
    private final ApplicationReader application;

    ModelReader(Relational relational) {
        this.relational = relational;
        this.application = new ApplicationReader(relational);
    }

    String basePackage() {
        return relational.setting(BASE_PACKAGE).map(name -> name.asLiteral().getString())
                .orElseThrow(() -> new Unsupported("The mapping names no map:basePackage"));
    }

    View view(Resource view, Slice slice) {
        var read = application.view(view, slice);
        var focus = read.focus();
        return new View(feature(view), name(view), mapped(view, ROW_TYPE).orElse(focus.table().entity().getLocalName() + "ListItem"),
                read.label(), read.route(), read.menuOrder(), read.roles(), constant(focus.table().source()),
                read.columns().stream().map(column -> column(view, column, focus)).toList(),
                read.search().map(search -> new Search(search.paths().stream().map(path -> value(path, focus)).toList(), search.noMatchText())),
                order(read), read.access().map(Sql::of), read.state(), read.emptyText(), read.dateTimePattern(),
                read.actions().stream().map(this::action).toList());
    }

    Action action(Resource action) {
        return action(application.action(action));
    }

    List<ApplicationReader.Invariant> invariants() {
        return application.invariants();
    }

    // The name of a view in Java, without "View".
    String name(Resource view) {
        return mapped(view, JAVA_NAME).orElse(view.getLocalName());
    }

    // The name of the package of a feature.
    String feature(Resource part) {
        var name = ApplicationReader.feature(part);
        if (!SourceVersion.isName(name)) throw new Unsupported("The feature of " + part + " gives no name of a Java package: \"" + name + "\"");
        return name;
    }

    Optional<String> mapped(Resource part, Property term) {
        return relational.mapped(part, term).map(name -> name.asLiteral().getString());
    }

    private Action action(ApplicationReader.Action read) {
        return new Action(feature(read.iri()), read.name(), read.label(), read.roles(), read.target(), Sql.of(read.found()),
                read.preconditions().stream().map(precondition -> new Precondition(precondition.ask(), Sql.of(precondition.sql()))).toList(),
                read.effect().stream().map(Sql::of).toList(),
                read.confirmation().map(told -> new Confirmation(told.text(), told.names(), told.values().map(Sql::of))));
    }

    private Column column(Resource view, ApplicationReader.Column column, SqlTranslator.Row focus) {
        if (!SourceVersion.isName(column.field()))
            throw new Unsupported("A column of " + view + " whose name \"" + column.field() + "\" is not a name in Java");
        return new Column(column.field(), column.header(), javaType(column.datatype(), column.nullable()), column.nullable(),
                value(column.path(), column.datatype(), focus));
    }

    // The order of the rows. The key is its last value, so that rows with the same values keep one order.
    private List<String> order(ApplicationReader.View view) {
        var keys = view.order().stream().map(key -> value(key.path(), view.focus())
                + key.collation().map(collation -> ".collate(\"" + collation + "\")").orElse("") + (key.descending() ? ".desc()" : ""));
        return Stream.concat(keys, Stream.of(constant(view.focus().table().source()) + ".ID")).toList();
    }

    private String value(List<Property> path, SqlTranslator.Row focus) {
        return value(path, application.datatype(path.getLast()), focus);
    }

    // A value of the row in jOOQ: a column of its table, or, through other entities, a subquery.
    private String value(List<Property> path, String datatype, SqlTranslator.Row focus) {
        var table = focus.table();
        if (path.size() > 1)
            return "DSL.field(\"" + escape(application.value(path, focus)) + "\", " + javaType(datatype, true) + ".class)";
        return constant(table.source()) + "." + constant(table.column(path.getLast()).map(Relational.Column::name)
                .or(() -> table.derived(path.getLast()).map(Relational.Derived::name))
                .orElseThrow(() -> new Unsupported("Not a column of " + table.name() + ": " + path.getLast())));
    }

    // The name that jOOQ gives to a table or a column.
    private static String constant(String name) {
        return name.toUpperCase(Locale.ROOT);
    }

    private static String javaType(String datatype, boolean nullable) {
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> "String";
            case "integer", "int" -> nullable ? "Integer" : "int";
            case "dateTime" -> "LocalDateTime";
            default -> throw new Unsupported("A column type: " + datatype);
        };
    }
}

package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.steps;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.springvaadin.Templates.escape;
import static org.softwarethatknows.app.springvaadin.Templates.lowerFirst;
import static org.softwarethatknows.app.springvaadin.Templates.upperFirst;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.SourceVersion;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.XSD;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.relational.MigrationGenerator;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.SqlTranslator;
import org.softwarethatknows.app.relational.Unsupported;

// The views, the actions and the invariants of a model as the templates write them: names of Java, and
// SQL. A part of a view or an action that it cannot give to them stops it (Unsupported).
final class ModelReader {

    // The mapping of a view to other names than those of the model.
    private static final Property JAVA_NAME = Relational.term("javaName");
    static final Property ROW_TYPE = Relational.term("rowType");
    private static final Property BASE_PACKAGE = Relational.term("basePackage");

    // The terms of app: and sh: that this class reads from each part. Another one stops it.
    private static final Set<Property> VIEW_TERMS = Set.of(FEATURE, ACTOR, SHOWS, IN_STATE, COLUMN, SEARCH_ON, ORDER_BY, EMPTY_TEXT,
            NO_MATCH_TEXT, ROW_ACTION, VIEW_ACTION);
    private static final Set<Property> COLUMN_TERMS = Set.of(SH_PATH, SH_NAME);
    private static final Set<Property> ORDER_TERMS = Set.of(SH_PATH, IGNORE_CASE, DESCENDING);
    private static final Set<Property> ACTION_TERMS = Set.of(FEATURE, ACTOR, TARGET, IN_STATE, PRECONDITION, CREATES, EFFECT,
            CONFIRMATION);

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

    // The message after an action: a text with {?name} for the values of a query.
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

    record Invariant(String violations, String message) {}

    private final Relational relational;
    private final SqlTranslator translator;

    ModelReader(Relational relational) {
        this.relational = relational;
        this.translator = new SqlTranslator(relational);
    }

    String basePackage() {
        return relational.setting(BASE_PACKAGE).map(name -> name.asLiteral().getString())
                .orElseThrow(() -> new Unsupported("The mapping names no map:basePackage"));
    }

    // --- views ---

    View view(Resource view, Slice slice) {
        Relational.onlyKnown(view, VIEW_TERMS);
        var entity = required(view, SHOWS).asResource();
        var table = relational.table(entity);
        var focus = new SqlTranslator.Row(table.source(), table);
        var label = label(view);
        var columns = columns(view, focus);
        var emptyText = required(view, EMPTY_TEXT).asLiteral().getString();
        var search = list(view, SEARCH_ON).stream().map(path -> value(steps(path), focus)).toList();
        var access = Sql.of(translator.readable(actors(view), focus));
        return new View(feature(view), name(view), mapped(view, ROW_TYPE).orElse(entity.getLocalName() + "ListItem"), label,
                path(label),
                slice.menuOrder(view), roles(view), constant(table.source()), columns,
                search.isEmpty() ? Optional.empty() : Optional.of(new Search(search, text(view, NO_MATCH_TEXT).orElse(emptyText))),
                order(view, focus),
                // A role that reads every row needs no condition: @RolesAllowed has checked the role.
                access.variables().contains("account") ? Optional.of(access) : Optional.empty(),
                state(view, focus), emptyText, dateTimePattern(columns),
                resources(view, ROW_ACTION).stream().filter(slice.actions()::contains).map(this::action).toList());
    }

    // The name of a view in Java, without "View".
    String name(Resource view) {
        return mapped(view, JAVA_NAME).orElse(view.getLocalName());
    }

    // The address of a page: the letters and digits of its label.
    static String path(String label) {
        return label.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-|-$", "");
    }

    // The columns of a view. A field has the name of its property; when two columns end in the same
    // property, each has the names of its whole path (holderName, itemName).
    private List<Column> columns(Resource view, SqlTranslator.Row focus) {
        var nodes = list(view, COLUMN).stream().map(RDFNode::asResource).toList();
        var last = nodes.stream().map(node -> path(node).getLast()).toList();
        var fields = new HashSet<>(Set.of("id"));
        return nodes.stream().map(node -> {
            Relational.onlyKnown(node, COLUMN_TERMS);
            var path = path(node);
            var property = path.getLast();
            var words = Collections.frequency(last, property) > 1 ? path : List.of(property);
            var field = lowerFirst(words.stream().map(word -> upperFirst(word.getLocalName())).collect(Collectors.joining()));
            if (!SourceVersion.isName(field) || !fields.add(field))
                throw new Unsupported("A column of " + view + " whose name \"" + field + "\" is taken, or is not a name in Java");
            var nullable = !path.stream().allMatch(this::hasValue);
            return new Column(field, text(node, SH_NAME).orElseGet(() -> Rdf.propertyName(relational.model(), property)),
                    javaType(property, nullable), nullable, value(path, focus));
        }).toList();
    }

    // The order of the rows. The key is its last value, so that rows with the same values keep one order.
    private List<String> order(Resource view, SqlTranslator.Row focus) {
        var keys = list(view, ORDER_BY).stream().map(RDFNode::asResource).map(key -> {
            Relational.onlyKnown(key, ORDER_TERMS);
            var collation = key.hasLiteral(IGNORE_CASE, true) ? MigrationGenerator.ORDERING_IGNORE_CASE : MigrationGenerator.ORDERING;
            return value(path(key), focus)
                    + (datatype(path(key).getLast()).equals(XSD.xstring.getURI()) ? ".collate(\"" + collation + "\")" : "")
                    + (key.hasLiteral(DESCENDING, true) ? ".desc()" : "");
        });
        return Stream.concat(keys, Stream.of(constant(focus.table().source()) + ".ID")).toList();
    }

    private Optional<String> dateTimePattern(List<Column> columns) {
        if (columns.stream().noneMatch(Column::date)) return Optional.empty();
        return Optional.of(values(relational.model(), DATE_TIME_PATTERN).findFirst()
                .orElseThrow(() -> new Unsupported("A date column, but the model has no app:dateTimePattern")).asLiteral().getString());
    }

    // --- actions ---

    Action action(Resource action) {
        if (action.hasProperty(INPUT)) throw new Unsupported("An action with inputs: not generated yet (" + action + ")");
        Relational.onlyKnown(action, ACTION_TERMS);
        var entity = resource(action, TARGET)
                .orElseThrow(() -> new Unsupported("An action without a target: not generated yet (" + action + ")"));
        var target = relational.table(entity);
        var focus = new SqlTranslator.Row("this_0", target);
        // The target must be readable by the account, and in the state of the action.
        var found = "SELECT EXISTS (SELECT 1 FROM " + target.name() + " this_0 WHERE this_0.id = " + SqlTranslator.THIS
                + " AND " + translator.readable(actors(action), focus) + state(action, focus).map(state -> " AND " + state).orElse("") + ")";
        var preconditions = resources(action, PRECONDITION).stream().map(precondition -> string(precondition, SH_ASK)).sorted()
                .map(ask -> new Precondition(ask.replaceAll("\\s+", " "), Sql.of(translator.ask(ask, target)))).toList();
        var created = resources(action, CREATES).stream()
                .collect(Collectors.toMap(node -> string(node, VARIABLE), node -> relational.table(required(node, CLASS).asResource())));
        var effect = translator.effect(required(action, EFFECT).asLiteral().getString(), target, created).stream().map(Sql::of).toList();
        return new Action(feature(action), action.getLocalName(), label(action), roles(action), label(entity), Sql.of(found),
                preconditions, effect, resource(action, CONFIRMATION).map(node -> confirmation(node, target)));
    }

    private Confirmation confirmation(Resource confirmation, Table target) {
        var text = label(confirmation);
        var names = placeholders(text);
        return new Confirmation(text, names, names.isEmpty() ? Optional.empty()
                : text(confirmation, SH_SELECT).map(select -> Sql.of(translator.select(select, target, names))));
    }

    // The invariants that read more than one row; the others are CHECK constraints of the tables.
    List<Invariant> invariants() {
        return relational.tables().stream().flatMap(table -> relational.constraints(table).stream()
                .filter(constraint -> translator.rowViolation(string(constraint, SH_SELECT), table).isEmpty())
                .map(constraint -> {
                    var message = string(constraint, SH_MESSAGE);
                    return new Invariant(translator.violations(string(constraint, SH_SELECT), table, placeholders(message)), message);
                })).sorted(Comparator.comparing(Invariant::message)).toList();
    }

    // The names of the {?name} placeholders of a message.
    private static List<String> placeholders(String message) {
        return Pattern.compile("\\{\\?(\\w+)\\}").matcher(message).results().map(match -> match.group(1)).distinct().toList();
    }

    // --- parts of views and actions ---

    private static List<Resource> actors(Resource part) {
        required(part, ACTOR);
        return resources(part, ACTOR);
    }

    private static List<String> roles(Resource part) {
        return actors(part).stream().map(role -> string(role, CODE)).sorted().toList();
    }

    private Optional<String> state(Resource part, SqlTranslator.Row focus) {
        return resource(part, IN_STATE)
                .map(state -> translator.condition(string(required(state, CONDITION).asResource(), SH_ASK), focus));
    }

    // The name of the package of a feature: the letters and digits of its label.
    String feature(Resource part) {
        var name = label(required(part, FEATURE).asResource()).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (!SourceVersion.isName(name)) throw new Unsupported("The feature of " + part + " gives no name of a Java package: \"" + name + "\"");
        return name;
    }

    // The value of a property that the part must have.
    private static RDFNode required(Resource part, Property property) {
        var statement = part.getProperty(property);
        if (statement == null) throw new Unsupported(part + " has no app:" + property.getLocalName());
        return statement.getObject();
    }

    Optional<String> mapped(Resource part, Property term) {
        return relational.mapped(part, term).map(name -> name.asLiteral().getString());
    }

    // --- values ---

    private static List<Property> path(Resource node) {
        return steps(node.getProperty(SH_PATH).getObject());
    }

    // A value of the row in jOOQ: a column of its table, or, through other entities, a subquery.
    private String value(List<Property> path, SqlTranslator.Row focus) {
        var last = path.getLast();
        var table = focus.table();
        if (path.size() > 1)
            return "DSL.field(\"" + escape(translator.pathValue(path, focus)) + "\", " + javaType(last, true) + ".class)";
        return constant(table.source()) + "." + constant(table.column(last).map(Relational.Column::name)
                .or(() -> table.derived(last).map(Relational.Derived::name))
                .orElseThrow(() -> new Unsupported("Not a column of " + table.name() + ": " + last)));
    }

    // The name that jOOQ gives to a table or a column.
    private static String constant(String name) {
        return name.toUpperCase(Locale.ROOT);
    }

    // Each row has a value: a column that is required, or a calculated value.
    private boolean hasValue(Property property) {
        return relational.tableOf(property).column(property).map(Relational.Column::required).orElse(true);
    }

    private String datatype(Property property) {
        var table = relational.tableOf(property);
        return table.column(property).flatMap(Relational.Column::datatype).or(() -> table.derived(property).map(Relational.Derived::datatype))
                .orElseThrow(() -> new Unsupported("No datatype: " + property));
    }

    private String javaType(Property property, boolean nullable) {
        var datatype = datatype(property);
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> "String";
            case "integer", "int" -> nullable ? "Integer" : "int";
            case "dateTime" -> "LocalDateTime";
            default -> throw new Unsupported("A column type: " + datatype);
        };
    }
}

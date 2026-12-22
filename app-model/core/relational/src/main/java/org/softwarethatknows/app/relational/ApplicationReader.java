package org.softwarethatknows.app.relational;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.steps;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.XSD;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.relational.Relational.Table;

// The views, the actions and the invariants of a model with their SQL, for the generator of any stack on
// PostgreSQL. In the SQL a parameter is a token (SqlTranslator: :this, :account, :role, :now). A part of a
// view or an action that is not read here stops the generator (Unsupported).
public final class ApplicationReader {

    // The terms of app: and sh: that this class reads from each part. Another one stops it.
    private static final Set<Property> VIEW_TERMS = Set.of(FEATURE, ACTOR, SHOWS, IN_STATE, COLUMN, SEARCH_ON, ORDER_BY, EMPTY_TEXT,
            NO_MATCH_TEXT, ROW_ACTION, VIEW_ACTION);
    private static final Set<Property> COLUMN_TERMS = Set.of(SH_PATH, SH_NAME);
    private static final Set<Property> ORDER_TERMS = Set.of(SH_PATH, IGNORE_CASE, DESCENDING);
    private static final Set<Property> ACTION_TERMS = Set.of(FEATURE, ACTOR, TARGET, IN_STATE, PRECONDITION, CREATES, EFFECT,
            CONFIRMATION);
    // The text of a search, for a stack that writes it in SQL.
    public static final String SEARCH = ":search";
    private static final Pattern PARAMETER = Pattern.compile(
            String.join("|", SqlTranslator.THIS, SqlTranslator.ACCOUNT, SqlTranslator.ROLE_PARAMETER, SqlTranslator.NOW, SEARCH));

    // nullable: a row can have no value.
    public record Column(String field, String header, List<Property> path, String datatype, boolean nullable) {}

    // The values that a search text is compared with: contained in one of them, ignoring case.
    public record Search(List<List<Property>> paths, String noMatchText) {}

    // collation: for a text.
    public record Order(List<Property> path, Optional<String> collation, boolean descending) {}

    // focus: the row that the values and the conditions read; access: no value when the roles of the view read every row.
    public record View(Resource iri, String feature, String label, String route, int menuOrder, List<String> roles,
            SqlTranslator.Row focus, List<Column> columns, Optional<Search> search, List<Order> order, Optional<String> access,
            Optional<String> state, String emptyText, Optional<String> dateTimePattern, List<Action> actions) {}

    public record Precondition(String ask, String sql) {}

    // The message after an action: a text with {?name} for the values of a query.
    public record Confirmation(String text, List<String> names, Optional<String> values) {}

    public record Action(Resource iri, String feature, String name, String label, List<String> roles, String target, String found,
            List<Precondition> preconditions, List<String> effect, Optional<Confirmation> confirmation) {}

    public record Invariant(String violations, String message) {}

    // An SQL text with its parameters as a database driver takes them, and their tokens in the sequence of the text.
    public record Bound(String text, List<String> parameters) {}

    private final Relational relational;
    private final SqlTranslator translator;

    public ApplicationReader(Relational relational) {
        this.relational = relational;
        this.translator = new SqlTranslator(relational);
    }

    // Writes each parameter token of an SQL text as the driver of the stack takes it.
    public static Bound bind(String sql, UnaryOperator<String> parameter) {
        return new Bound(PARAMETER.matcher(sql).replaceAll(match -> Matcher.quoteReplacement(parameter.apply(match.group()))),
                PARAMETER.matcher(sql).results().map(MatchResult::group).toList());
    }

    // --- views ---

    public View view(Resource view, Slice slice) {
        Relational.onlyKnown(view, VIEW_TERMS);
        var table = relational.table(required(view, SHOWS).asResource());
        var focus = new SqlTranslator.Row(table.source(), table);
        var label = label(view);
        var columns = columns(view);
        var emptyText = required(view, EMPTY_TEXT).asLiteral().getString();
        var search = list(view, SEARCH_ON).stream().map(Rdf::steps).toList();
        var access = translator.readable(actors(view), focus);
        return new View(view, feature(view), label, route(label), slice.menuOrder(view), roles(view), focus, columns,
                search.isEmpty() ? Optional.empty() : Optional.of(new Search(search, text(view, NO_MATCH_TEXT).orElse(emptyText))),
                order(view),
                // A role that reads every row needs no condition: the roles of the view are checked before.
                access.contains(SqlTranslator.ACCOUNT) ? Optional.of(access) : Optional.empty(),
                state(view, focus), emptyText, dateTimePattern(columns),
                resources(view, ROW_ACTION).stream().filter(slice.actions()::contains).map(this::action).toList());
    }

    // The address of a page: the letters and digits of its label.
    public static String route(String label) {
        return label.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-|-$", "");
    }

    // A value of the row as SQL: a column (the view of the table has the calculated values too), or, through
    // other entities, a subquery.
    public String value(List<Property> path, SqlTranslator.Row focus) {
        return focus.table().derived(path.getLast()).filter(_ -> path.size() == 1).map(derived -> focus.alias() + "." + derived.name())
                .orElseGet(() -> translator.pathValue(path, focus));
    }

    // The columns of a view. A field has the name of its property; when two columns end in the same
    // property, each has the names of its whole path (holderName, itemName).
    private List<Column> columns(Resource view) {
        var nodes = list(view, COLUMN).stream().map(RDFNode::asResource).toList();
        var last = nodes.stream().map(node -> path(node).getLast()).toList();
        var fields = new HashSet<>(Set.of("id"));
        return nodes.stream().map(node -> {
            Relational.onlyKnown(node, COLUMN_TERMS);
            var path = path(node);
            var property = path.getLast();
            var words = Collections.frequency(last, property) > 1 ? path : List.of(property);
            var field = lowerFirst(words.stream().map(word -> upperFirst(word.getLocalName())).collect(Collectors.joining()));
            if (!fields.add(field)) throw new Unsupported("A column of " + view + " whose name \"" + field + "\" is taken");
            return new Column(field, text(node, SH_NAME).orElseGet(() -> Rdf.propertyName(relational.model(), property)), path,
                    datatype(property), !path.stream().allMatch(this::hasValue));
        }).toList();
    }

    private List<Order> order(Resource view) {
        return list(view, ORDER_BY).stream().map(RDFNode::asResource).map(key -> {
            Relational.onlyKnown(key, ORDER_TERMS);
            var collation = key.hasLiteral(IGNORE_CASE, true) ? MigrationGenerator.ORDERING_IGNORE_CASE : MigrationGenerator.ORDERING;
            return new Order(path(key), datatype(path(key).getLast()).equals(XSD.xstring.getURI()) ? Optional.of(collation) : Optional.empty(),
                    key.hasLiteral(DESCENDING, true));
        }).toList();
    }

    private Optional<String> dateTimePattern(List<Column> columns) {
        if (columns.stream().noneMatch(column -> column.datatype().equals(XSD.dateTime.getURI()))) return Optional.empty();
        return Optional.of(values(relational.model(), DATE_TIME_PATTERN).findFirst()
                .orElseThrow(() -> new Unsupported("A date column, but the model has no app:dateTimePattern")).asLiteral().getString());
    }

    // --- actions ---

    public Action action(Resource action) {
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
                .map(ask -> new Precondition(ask.replaceAll("\\s+", " "), translator.ask(ask, target))).toList();
        var created = resources(action, CREATES).stream()
                .collect(Collectors.toMap(node -> string(node, VARIABLE), node -> relational.table(required(node, CLASS).asResource())));
        var effect = translator.effect(required(action, EFFECT).asLiteral().getString(), target, created);
        return new Action(action, feature(action), action.getLocalName(), label(action), roles(action), label(entity), found,
                preconditions, effect, resource(action, CONFIRMATION).map(node -> confirmation(node, target)));
    }

    private Confirmation confirmation(Resource confirmation, Table target) {
        var text = label(confirmation);
        var names = placeholders(text);
        return new Confirmation(text, names, names.isEmpty() ? Optional.empty()
                : text(confirmation, SH_SELECT).map(select -> translator.select(select, target, names)));
    }

    // The invariants that read more than one row; the others are CHECK constraints of the tables.
    public List<Invariant> invariants() {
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

    // The name of a feature for the code: the letters and digits of its label.
    public static String feature(Resource part) {
        return label(required(part, FEATURE).asResource()).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    // The value of a property that the part must have.
    private static RDFNode required(Resource part, Property property) {
        var statement = part.getProperty(property);
        if (statement == null) throw new Unsupported(part + " has no app:" + property.getLocalName());
        return statement.getObject();
    }

    private static List<Property> path(Resource node) {
        return steps(node.getProperty(SH_PATH).getObject());
    }

    // Each row has a value: a column that is required, or a calculated value.
    private boolean hasValue(Property property) {
        return relational.tableOf(property).column(property).map(Relational.Column::required).orElse(true);
    }

    public String datatype(Property property) {
        var table = relational.tableOf(property);
        return table.column(property).flatMap(Relational.Column::datatype).or(() -> table.derived(property).map(Relational.Derived::datatype))
                .orElseThrow(() -> new Unsupported("No datatype: " + property));
    }

    public static String lowerFirst(String name) {
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    private static String upperFirst(String name) {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}

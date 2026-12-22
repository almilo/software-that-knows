package org.softwarethatknows.app.core;

import com.ibm.icu.text.Collator;
import com.ibm.icu.util.ULocale;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.datatypes.TypeMapper;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.query.QueryExecutionFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.shacl.ShaclValidator;
import org.apache.jena.shacl.Shapes;
import org.apache.jena.sparql.expr.NodeValue;
import org.apache.jena.update.UpdateAction;
import org.apache.jena.vocabulary.RDF;

// The reference engine: it runs a domain model as core/vocabulary/app.ttl defines the vocabulary.
//
//   derive    the states and the derived values, from the stored data
//   check     the invariants (SHACL Core, SHACL-SPARQL, app:unique) on the stored and derived data
//   act       an action, in one transaction: role, target, preconditions, effect,
//             invariants, confirmation; all or nothing
//   view      the rows of a view that the account may read, searched, sorted, with their columns
//   details   one row with the rows that belong to it
//   form      what the form of an action shows before the person enters something
//
// It knows the vocabulary and nothing about a domain. It is not written for speed: it derives
// everything again for each call. Not thread-safe.
public final class Engine {

    /** Refused: the action would break an invariant, and it changed nothing. */
    public enum Status { DONE, REFUSED }

    public record Violation(Resource focus, String path, String message) {}

    // errors: for each input that is refused, the name of its field and the message. opens: the page after the action.
    public record Outcome(Status status, List<String> messages, Map<String, String> errors, Optional<Page> opens) {}

    public record Row(Resource subject, List<String> values, List<Resource> actions) {}

    // opens: the page that opens in the place of the rows.
    public record Table(List<String> columns, List<Row> rows, String emptyMessage, List<Resource> viewActions, Optional<Page> opens) {}

    // One row on a page of its own, or in a section of the page of another row; or a view, without a row.
    public record Page(Resource part, List<Field> fields, List<Section> sections) {}

    public record Field(String name, String value) {}

    public record Section(Optional<String> label, String emptyText, List<Page> rows) {}

    // target: what the form shows of its target. choices: the names of the rows that can be chosen.
    public record Form(Page target, List<Input> inputs) {}

    public record Input(String name, String value, List<String> choices) {}

    /** The role may not do the action or open the view. */
    public static final class Denied extends RuntimeException {
        Denied(String message) {
            super(message);
        }
    }

    /** The target does not exist, or the person may not read it, or it is not in the state the action needs. */
    public static final class NotFound extends RuntimeException {
        private final String text;

        // text: what the application says to the person, or an empty text.
        NotFound(String message, String text) {
            super(message);
            this.text = text;
        }

        public String text() {
            return text;
        }
    }

    /** A precondition is false: an error of the caller, not an outcome for the person. */
    public static final class PreconditionFailed extends RuntimeException {
        PreconditionFailed(String message) {
            super(message);
        }
    }

    // The name of a row that an action stores, before its number.
    private static final String STORED = "urn:stored:";

    private final Knowledge knowledge;
    private final Shapes shapes;
    private Model data;
    private int stored;

    public Engine(Knowledge knowledge, Model data) {
        this.knowledge = knowledge;
        this.shapes = Shapes.parse(knowledge.model().getGraph());
        this.data = ModelFactory.createDefaultModel().add(data);
    }

    /** The stored data. */
    public Model data() {
        return data;
    }

    /** The stored data with the states and the values that the rules derive. */
    public Model derived() {
        return derive(data);
    }

    /** The invariants that the stored data breaks. */
    public List<Violation> violations() {
        return check(derive(data));
    }

    // account, target, under: null for none. inputs: by the local name of the property; one that is missing keeps
    // the value that the form starts with, and an empty text is no value.
    public Outcome act(Resource action, Resource account, Resource target, Resource under, Map<String, RDFNode> inputs, LocalDateTime now) {
        var definition = knowledge.action(action);
        var role = roleOf(account);
        allow(role, action);

        var today = ResourceFactory.createTypedLiteral(now.toLocalDate().toString(), XSDDatatype.XSDdate);
        var bindings = new HashMap<String, RDFNode>();
        if (account != null) bindings.put("account", account);
        bindings.put("now", ResourceFactory.createTypedLiteral(
                now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME), XSDDatatype.XSDdateTime));
        bindings.put("today", today);
        if (target != null) bindings.put("this", target);

        var current = derive(data);
        find(current, definition, role, account, target, under);
        for (var precondition : definition.preconditions())
            if (!ask(current, precondition, bindings)) throw new PreconditionFailed(action + ": " + precondition);

        for (var input : definition.inputs()) {
            var value = inputs.getOrDefault(input.getLocalName(), startsWithToday(input) ? today : null);
            entered(input, Vocabulary.TODAY.equals(value) ? today : value)
                    .ifPresent(entered -> bindings.put(input.getLocalName(), entered));
        }
        for (var creation : definition.creates())
            bindings.put(creation.variable(), ResourceFactory.createResource(STORED + ++stored));

        var next = ModelFactory.createDefaultModel().add(data);
        UpdateAction.parseExecute(bind(definition.effect(), bindings), next);
        var violations = Stream.concat(check(derive(next)).stream(), tooLate(definition, bindings, today)).toList();
        if (!violations.isEmpty()) return refused(definition, violations);

        data = next;
        var messages = definition.confirmation()
                .map(confirmation -> List.of(confirm(confirmation, derive(next), bindings)))
                .orElse(List.of());
        return new Outcome(Status.DONE, messages, Map.of(),
                definition.next().map(page -> page(page, definition, target, bindings, derive(next))));
    }

    // The target of an action exists, the account may read it, it is in the state of the action, and it is
    // linked to the row that it is reached through.
    private void find(Model current, Knowledge.Action definition, Resource role, Resource account, Resource target, Resource under) {
        if (definition.target().isEmpty()) return;
        var entity = definition.target().get();
        var through = definition.under().flatMap(link -> shape(link, Vocabulary.SH_CLASS)).map(RDFNode::asResource);
        if (under != null && !current.contains(under, RDF.type, through.orElseThrow())) throw notFound(definition.iri(), through.get(), under);
        var found = target != null
                && current.contains(target, RDF.type, entity)
                && readable(current, entity, role, target, account)
                && definition.inState().map(state -> current.contains(target, Vocabulary.IN, state)).orElse(true)
                && definition.under().map(link -> under == null || current.contains(target, link, under)).orElse(true);
        if (!found) throw notFound(definition.iri(), entity, target);
    }

    private NotFound notFound(Resource part, Resource entity, Resource row) {
        return new NotFound(part + ": no " + entity + " " + row, Rdf.string(entity.inModel(knowledge.model()), Vocabulary.NOT_FOUND_TEXT));
    }

    // The value of an input: typed, without the spaces around it if the shape says so; an empty text is no value.
    private Optional<RDFNode> entered(Property input, RDFNode value) {
        if (value == null || !value.isLiteral()) return Optional.ofNullable(value);
        var text = value.asLiteral().getLexicalForm();
        var kept = shape(input, Vocabulary.TRIMMED).isPresent() ? text.strip() : text;
        return kept.isEmpty() ? Optional.empty()
                : Optional.of(typed(ResourceFactory.createStringLiteral(kept), Rdf.datatype(knowledge.model(), input)));
    }

    private Optional<RDFNode> shape(Property property, Property term) {
        return Rdf.ofShape(knowledge.model(), property, term);
    }

    private boolean startsWithToday(Property input) {
        return shape(input, Vocabulary.SH_DEFAULT_VALUE).filter(Vocabulary.TODAY::equals).isPresent();
    }

    // app:notAfter: the dates that are after the day of the action.
    private Stream<Violation> tooLate(Knowledge.Action definition, Map<String, RDFNode> bindings, RDFNode today) {
        return definition.inputs().stream()
                .filter(input -> shape(input, Vocabulary.NOT_AFTER).isPresent() && bindings.containsKey(input.getLocalName()))
                .filter(input -> NodeValue.compareAlways(NodeValue.makeNode(bindings.get(input.getLocalName()).asNode()),
                        NodeValue.makeNode(today.asNode())) > 0)
                .map(input -> new Violation(null, "<" + input + ">", Rdf.subjects(knowledge.model(), Vocabulary.SH_PATH, input)
                        .filter(shape -> shape.hasProperty(Vocabulary.NOT_AFTER)).map(shape -> Rdf.string(shape, Vocabulary.SH_MESSAGE))
                        .findFirst().orElseThrow()));
    }

    // The message of a broken rule is on the field of its input, or else a message of the action.
    private Outcome refused(Knowledge.Action definition, List<Violation> violations) {
        var errors = new LinkedHashMap<String, String>();
        for (var input : definition.inputs())
            violations.stream().filter(violation -> violation.path().equals("<" + input + ">")).map(Violation::message).sorted().findFirst()
                    .ifPresent(message -> errors.put(Rdf.propertyName(knowledge.model(), input), message));
        var others = violations.stream()
                .filter(violation -> definition.inputs().stream().noneMatch(input -> violation.path().equals("<" + input + ">")))
                .map(Violation::message).distinct().sorted();
        return new Outcome(Status.REFUSED, Stream.concat(definition.refusedText().stream(), others).toList(), errors, Optional.empty());
    }

    public Form form(Resource action, Resource account, Resource target, Resource under, LocalDateTime now) {
        var definition = knowledge.action(action);
        var role = roleOf(account);
        allow(role, action);
        var current = derive(data);
        find(current, definition, role, account, target, under);
        var inputs = definition.inputs().stream().map(input -> new Input(Rdf.propertyName(knowledge.model(), input),
                startsWithToday(input) ? now.toLocalDate().toString() : "", choices(input, current))).toList();
        return new Form(page(action, definition.content(), target, current), inputs);
    }

    // The names of the rows that can be chosen for an input, in their order.
    private List<String> choices(Property input, Model model) {
        return shape(input, Vocabulary.SH_CLASS).map(RDFNode::asResource).stream()
                .flatMap(entity -> model.listSubjectsWithProperty(RDF.type, entity).toList().stream()
                        .map(row -> row.getProperty(entity.getPropertyResourceValue(Vocabulary.DISPLAYED_BY).as(Property.class)).getObject()))
                .sorted((a, b) -> compare(a, b, false, knowledge.collation())).map(Engine::text).toList();
    }

    public Page details(Resource details, Resource account, Resource row) {
        var definition = knowledge.details(details).orElseThrow();
        var role = roleOf(account);
        allow(role, details);
        var current = derive(data);
        if (row == null || !current.contains(row, RDF.type, definition.shows()) || !readable(current, definition.shows(), role, row, account))
            throw notFound(details, definition.shows(), row);
        return page(details, definition.content(), row, current);
    }

    // The page that opens after an action: a view; or the details of the row that the action creates, of its
    // target, or of the row that its target is linked to.
    private Page page(Resource next, Knowledge.Action action, Resource target, Map<String, RDFNode> bindings, Model model) {
        var details = knowledge.details(next).orElse(null);
        if (details == null) return new Page(next, List.of(), List.of());
        var row = action.creates().stream().filter(creation -> creation.entity().equals(details.shows()))
                .map(creation -> bindings.get(creation.variable()).asResource()).findFirst()
                .orElseGet(() -> action.target().filter(details.shows()::equals).isPresent() ? target
                        : target.inModel(model).getPropertyResourceValue(Rdf.link(knowledge.model(), action.target().orElseThrow(), details.shows()).orElseThrow()));
        return page(next, details.content(), row, model);
    }

    private Page page(Resource part, Knowledge.Content content, Resource row, Model model) {
        return new Page(part, content.columns().stream().map(column -> new Field(column.name(), value(model, row, column))).toList(),
                content.parts().stream().map(section -> {
                    var rows = model.listSubjectsWithProperty(section.through(), row).toList().stream()
                            .sorted(order(model, section.orderBy(), Function.identity()))
                            .map(linked -> page(section.through(), section.content(), linked, model)).toList();
                    return new Section(section.label(), section.emptyText(), rows);
                }).toList());
    }

    // The text of a confirmation, with {?name} replaced by the values of the first row of its query.
    private String confirm(Knowledge.Confirmation confirmation, Model model, Map<String, RDFNode> bindings) {
        var text = confirmation.text();
        if (confirmation.select().isEmpty()) return text;
        try (var execution = QueryExecutionFactory.create(bind(confirmation.select().get(), bindings), model)) {
            var rows = execution.execSelect();
            if (!rows.hasNext()) return text;
            var row = rows.next();
            for (var name : (Iterable<String>) row::varNames) text = text.replace("{?" + name + "}", text(row.get(name)));
        }
        return text;
    }

    private void allow(Resource role, Resource part) {
        if (role != null && !knowledge.actors(part).contains(role)) throw new Denied(role + " may not use " + part);
    }

    private boolean readable(Model model, Resource entity, Resource role, Resource row, Resource account) {
        if (role == null) return true;
        var bindings = Map.<String, RDFNode>of("this", row, "account", account);
        return knowledge.access(entity, role).stream()
                .anyMatch(rule -> rule.when().map(ask -> ask(model, ask, bindings)).orElse(true));
    }

    public Table view(Resource view, Resource account, String search) {
        var definition = knowledge.view(view);
        var role = roleOf(account);
        allow(role, view);
        var current = derive(data);
        var text = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);

        var rows = new ArrayList<Row>();
        var visible = 0;
        for (var subject : current.listSubjectsWithProperty(RDF.type, definition.shows()).toList()) {
            if (definition.inState().isPresent() && !current.contains(subject, Vocabulary.IN, definition.inState().get()))
                continue;
            if (!readable(current, definition.shows(), role, subject, account)) continue;
            visible++;
            if (!text.isEmpty() && definition.searchOn().stream()
                    .flatMap(path -> values(current, subject, path).stream())
                    .map(value -> text(value).toLowerCase(Locale.ROOT))
                    .noneMatch(value -> definition.startsWith() ? value.startsWith(text) : value.contains(text)))
                continue;
            var values = definition.columns().stream()
                    .map(column -> value(current, subject, column))
                    .toList();
            var actions = definition.rowActions().stream()
                    .filter(action -> role == null || knowledge.actors(action).contains(role))
                    .toList();
            rows.add(new Row(subject, values, actions));
        }
        rows.sort(order(current, definition.orderBy(), Row::subject));
        var viewActions = definition.viewActions().stream()
                .filter(action -> role == null || knowledge.actors(action).contains(role))
                .toList();
        var message = visible > 0 && rows.isEmpty()
                ? definition.noMatchText().orElse(definition.emptyText())
                : definition.emptyText();
        return new Table(
                definition.columns().stream().map(Knowledge.Column::name).toList(),
                rows,
                message,
                viewActions,
                rows.size() == 1 ? definition.onlyMatchOpens().flatMap(knowledge::details)
                        .map(details -> page(details.iri(), details.content(), rows.getFirst().subject(), current)) : Optional.empty());
    }

    // The states first (they depend on the stored data only), then the rules in sh:order, again and
    // again until nothing new is derived.
    private Model derive(Model stored) {
        var model = ModelFactory.createDefaultModel().add(stored);
        long size;
        do {
            size = model.size();
            for (var state : knowledge.states()) {
                for (var focus : model.listSubjectsWithProperty(RDF.type, state.entity()).toList()) {
                    if (ask(model, state.ask(), Map.of("this", focus))) model.add(focus, Vocabulary.IN, state.iri());
                }
            }
            for (var rule : knowledge.rules()) {
                for (var focus : model.listSubjectsWithProperty(RDF.type, rule.entity()).toList()) {
                    var query = bind(rule.construct(), Map.of("this", focus));
                    try (var execution = QueryExecutionFactory.create(query, model)) {
                        model.add(execution.execConstruct());
                    }
                }
            }
        } while (model.size() != size);
        return model;
    }

    private List<Violation> check(Model model) {
        var report = ShaclValidator.get().validate(shapes, model.getGraph());
        return report.getEntries().stream()
                .map(entry -> new Violation(
                        model.wrapAsResource(entry.focusNode()),
                        entry.resultPath() == null ? "" : entry.resultPath().toString(),
                        entry.message()))
                .toList();
    }

    // Null in an application without sign-in: nothing depends on the role then.
    private Resource roleOf(Resource account) {
        if (knowledge.accountClass().isEmpty()) return null;
        if (!data.contains(account, RDF.type, knowledge.accountClass().get()))
            throw new Denied("Unknown account: " + account);
        return data.getRequiredProperty(account, knowledge.roleProperty().orElseThrow()).getResource();
    }

    private boolean ask(Model model, String query, Map<String, RDFNode> bindings) {
        try (var execution = QueryExecutionFactory.create(bind(query, bindings), model)) {
            return execution.execAsk();
        }
    }

    private String value(Model model, Resource row, Knowledge.Column column) {
        var values = values(model, row, column.path());
        return column.joinedBy()
                .map(between -> values.stream().sorted((a, b) -> compare(a, b, false, knowledge.collation())).map(Engine::text).collect(Collectors.joining(between)))
                .orElseGet(() -> values.stream().findFirst().map(Engine::text).orElse(""));
    }

    private static List<RDFNode> values(Model model, Resource subject, String path) {
        var query = bind("SELECT ?value WHERE { $this " + path + " ?value }", Map.of("this", subject));
        var result = new ArrayList<RDFNode>();
        try (var execution = QueryExecutionFactory.create(query, model)) {
            execution.execSelect().forEachRemaining(row -> result.add(row.get("value")));
        }
        return result;
    }

    // The order of rows; rows with the same values keep one fixed order.
    private <T> Comparator<T> order(Model model, List<Knowledge.Order> orders, Function<T, Resource> subject) {
        Comparator<T> comparator = null;
        for (var order : orders) {
            Comparator<T> next = order.recorded() ? Comparator.comparing(row -> recorded(subject.apply(row))) : (a, b) -> compare(
                    values(model, subject.apply(a), order.path()).stream().findFirst().orElse(null),
                    values(model, subject.apply(b), order.path()).stream().findFirst().orElse(null),
                    order.ignoreCase(), knowledge.collation());
            if (order.descending()) next = next.reversed();
            comparator = comparator == null ? next : comparator.thenComparing(next);
        }
        Comparator<T> byIri = Comparator.comparing(row -> subject.apply(row).toString());
        return comparator == null ? byIri : comparator.thenComparing(byIri);
    }

    // The place of a row in the order of storing: the number at the end of its name in the given data, then
    // the rows that actions stored.
    private static long recorded(Resource row) {
        var number = Long.parseLong("0" + row.toString().replaceFirst("^.*?(\\d*)$", "$1"));
        return row.toString().startsWith(STORED) ? number + (1L << 40) : number;
    }

    // Rows without a value come last. Texts are compared by the collation of the model (without one:
    // by code point, in lower case with ignoreCase); other values in the order of SPARQL's ORDER BY.
    private static int compare(RDFNode a, RDFNode b, boolean ignoreCase, Optional<Resource> collation) {
        if (a == null || b == null) return a == null ? (b == null ? 0 : 1) : -1;
        if (isText(a) && isText(b)) {
            if (collation.filter(Vocabulary.UNICODE_ROOT::equals).isPresent()) {
                var collator = Collator.getInstance(ULocale.ROOT);
                collator.setStrength(ignoreCase ? Collator.SECONDARY : Collator.TERTIARY);
                return collator.compare(text(a), text(b));
            }
            if (collation.isPresent()) throw new IllegalStateException("Unknown collation " + collation.get());
            if (ignoreCase) return text(a).toLowerCase(Locale.ROOT).compareTo(text(b).toLowerCase(Locale.ROOT));
        }
        return NodeValue.compareAlways(NodeValue.makeNode(a.asNode()), NodeValue.makeNode(b.asNode()));
    }

    private static boolean isText(RDFNode node) {
        if (!node.isLiteral()) return false;
        var type = node.asLiteral().getDatatypeURI();
        return XSDDatatype.XSDstring.getURI().equals(type) || RDF.langString.getURI().equals(type);
    }

    // An input takes the datatype of its property shape: an entered 3 is an xsd:integer when the
    // shape says so. A value that is not of that datatype stays as it is, and the shape refuses it.
    private static RDFNode typed(RDFNode value, Optional<String> datatype) {
        if (!value.isLiteral() || datatype.isEmpty()) return value;
        var type = TypeMapper.getInstance().getSafeTypeByName(datatype.get());
        var lexical = value.asLiteral().getLexicalForm();
        return type.isValid(lexical) ? ResourceFactory.createTypedLiteral(lexical, type) : value;
    }

    private static String text(RDFNode node) {
        return node.isLiteral() ? node.asLiteral().getLexicalForm() : node.toString();
    }

    private static String bind(String text, Map<String, RDFNode> bindings) {
        var query = new ParameterizedSparqlString(text);
        bindings.forEach(query::setParam);
        return query.toString();
    }
}

package org.softwarethatknows.app.core;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.query.QueryExecutionFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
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
//   act       an action, in one transaction: role, target, preconditions, refusals, effect,
//             invariants, confirmation; all or nothing
//   view      the rows of a view that the account may read, searched, sorted, with their columns
//
// It knows the vocabulary and nothing about a domain. It is not written for speed: it derives
// everything again for each call. Not thread-safe.
public final class Engine {

    public enum Status { DONE, REFUSED, INVALID }

    public record Violation(Resource focus, String path, String message) {}

    public record Outcome(Status status, List<String> messages, List<Resource> findings, Map<String, Resource> created) {}

    public record Row(Resource subject, List<String> values, List<Resource> actions) {}

    public record Table(List<String> columns, List<Row> rows, String emptyMessage, List<Resource> viewActions) {}

    /** The role may not do the action or open the view. */
    public static final class Denied extends RuntimeException {
        Denied(String message) {
            super(message);
        }
    }

    /** The target does not exist, or the person may not read it, or it is not in the state the action needs. */
    public static final class NotFound extends RuntimeException {
        NotFound(String message) {
            super(message);
        }
    }

    /** A precondition is false: an error of the caller, not an outcome for the person. */
    public static final class PreconditionFailed extends RuntimeException {
        PreconditionFailed(String message) {
            super(message);
        }
    }

    private final Knowledge knowledge;
    private final Shapes shapes;
    private Model data;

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

    public Outcome act(Resource action, Resource account, Resource target, Map<String, RDFNode> inputs, LocalDateTime now) {
        var definition = knowledge.action(action);
        var role = roleOf(account);
        if (!definition.actors().contains(role)) throw new Denied(role + " may not do " + action);

        var bindings = new HashMap<String, RDFNode>();
        bindings.put("account", account);
        bindings.put("now", ResourceFactory.createTypedLiteral(
                now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME), XSDDatatype.XSDdateTime));
        if (target != null) bindings.put("this", target);

        var current = derive(data);
        if (definition.target().isPresent()) {
            var entity = definition.target().get();
            var found = target != null
                    && current.contains(target, RDF.type, entity)
                    && readable(current, entity, role, target, account)
                    && definition.inState().map(state -> current.contains(target, Vocabulary.IN, state)).orElse(true);
            if (!found) throw new NotFound(action + ": no " + entity + " " + target);
        }
        for (var precondition : definition.preconditions())
            if (!ask(current, precondition, bindings)) throw new PreconditionFailed(action + ": " + precondition);

        var findings = definition.refusals().stream()
                .filter(refusal -> ask(current, refusal.ask(), bindings))
                .map(Knowledge.Refusal::finding)
                .toList();
        if (!findings.isEmpty())
            return new Outcome(Status.REFUSED, findings.stream().map(knowledge::label).toList(), findings, Map.of());

        for (var input : definition.inputs()) {
            var value = inputs.get(input.getLocalName());
            if (value != null) bindings.put(input.getLocalName(), typed(value, knowledge.datatype(input)));
        }
        var created = new LinkedHashMap<String, Resource>();
        for (var creation : definition.creates()) {
            var resource = ResourceFactory.createResource("urn:uuid:" + UUID.randomUUID());
            created.put(creation.variable(), resource);
            bindings.put(creation.variable(), resource);
        }

        var next = ModelFactory.createDefaultModel().add(data);
        UpdateAction.parseExecute(bind(definition.effect(), bindings), next);
        var violations = check(derive(next));
        if (!violations.isEmpty())
            return new Outcome(Status.INVALID, violations.stream().map(Violation::message).distinct().toList(), List.of(), Map.of());

        data = next;
        var messages = definition.confirmation()
                .map(confirmation -> List.of(confirm(confirmation, derive(next), bindings)))
                .orElse(List.of());
        return new Outcome(Status.DONE, messages, List.of(), created);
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

    private boolean readable(Model model, Resource entity, Resource role, Resource row, Resource account) {
        var bindings = Map.<String, RDFNode>of("this", row, "account", account);
        return knowledge.access(entity, role).stream()
                .anyMatch(rule -> rule.when().map(ask -> ask(model, ask, bindings)).orElse(true));
    }

    public Table view(Resource view, Resource account, String search) {
        var definition = knowledge.view(view);
        var role = roleOf(account);
        if (!definition.actors().contains(role)) throw new Denied(role + " may not open " + view);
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
                    .noneMatch(value -> text(value).toLowerCase(Locale.ROOT).contains(text)))
                continue;
            var values = definition.columns().stream()
                    .map(column -> values(current, subject, column.path()).stream().findFirst().map(Engine::text).orElse(""))
                    .toList();
            var actions = definition.rowActions().stream()
                    .filter(action -> knowledge.action(action).actors().contains(role))
                    .toList();
            rows.add(new Row(subject, values, actions));
        }
        rows.sort(order(current, definition, knowledge.collation()));
        var viewActions = definition.viewActions().stream()
                .filter(action -> knowledge.action(action).actors().contains(role))
                .toList();
        var message = visible > 0 && rows.isEmpty()
                ? definition.noMatchText().orElse(definition.emptyText())
                : definition.emptyText();
        return new Table(
                definition.columns().stream().map(Knowledge.Column::name).toList(),
                rows,
                message,
                viewActions);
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

    private Resource roleOf(Resource account) {
        if (!data.contains(account, RDF.type, knowledge.accountClass()))
            throw new Denied("Unknown account: " + account);
        return data.getRequiredProperty(account, knowledge.roleProperty()).getResource();
    }

    private boolean ask(Model model, String query, Map<String, RDFNode> bindings) {
        try (var execution = QueryExecutionFactory.create(bind(query, bindings), model)) {
            return execution.execAsk();
        }
    }

    private static List<RDFNode> values(Model model, Resource subject, String path) {
        var query = bind("SELECT ?value WHERE { $this " + path + " ?value }", Map.of("this", subject));
        var result = new ArrayList<RDFNode>();
        try (var execution = QueryExecutionFactory.create(query, model)) {
            execution.execSelect().forEachRemaining(row -> result.add(row.get("value")));
        }
        return result;
    }

    private static Comparator<Row> order(Model model, Knowledge.View view, java.util.Optional<Resource> collation) {
        Comparator<Row> comparator = (a, b) -> 0;
        for (var order : view.orderBy()) {
            Comparator<Row> next = (a, b) -> compare(
                    values(model, a.subject(), order.path()).stream().findFirst().orElse(null),
                    values(model, b.subject(), order.path()).stream().findFirst().orElse(null),
                    order.ignoreCase(), collation);
            comparator = comparator.thenComparing(order.descending() ? next.reversed() : next);
        }
        return comparator;
    }

    // Rows without a value come last. Texts are compared by the collation of the model (without one:
    // by code point, in lower case with ignoreCase); other values in the order of SPARQL's ORDER BY.
    private static int compare(RDFNode a, RDFNode b, boolean ignoreCase, java.util.Optional<Resource> collation) {
        if (a == null || b == null) return a == null ? (b == null ? 0 : 1) : -1;
        if (isText(a) && isText(b)) {
            if (collation.filter(Vocabulary.UNICODE_ROOT::equals).isPresent()) {
                var collator = com.ibm.icu.text.Collator.getInstance(com.ibm.icu.util.ULocale.ROOT);
                collator.setStrength(ignoreCase ? com.ibm.icu.text.Collator.SECONDARY : com.ibm.icu.text.Collator.TERTIARY);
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
    private static RDFNode typed(RDFNode value, java.util.Optional<String> datatype) {
        if (!value.isLiteral() || datatype.isEmpty()) return value;
        var type = org.apache.jena.datatypes.TypeMapper.getInstance().getSafeTypeByName(datatype.get());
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

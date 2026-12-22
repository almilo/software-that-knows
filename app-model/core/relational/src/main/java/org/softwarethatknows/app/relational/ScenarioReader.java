package org.softwarethatknows.app.relational;

import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.Relational.Table;

// The scenarios of a slice for the test of any stack: the reference engine runs each one, and its results
// are the expected results of the test, which does the same steps on the stack, on the same test data.
//
// A scenario is generated when the slice has every view and action of its steps. A step signs in the
// account by the property that map:signIn names. The rows of a view have no id; a date and time that the
// stack writes during the test stands for the engine's time of the action ($now) as {now}. For a refused
// action the stack shows one of the messages of the engine.
public final class ScenarioReader {

    public static final String NOW_MARK = "{now}";

    // The time of the actions for the engine: after every time in the test data.
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);
    private static final Property SIGN_IN = Relational.term("signIn");

    public record Scenario(String name, String label, List<String> basedOn, List<Row> given, List<Step> steps) {}

    // A row of the database. The first value is the id, if the name of the resource has one.
    public record Row(String table, List<Value> values) {}

    // type: the local name of an XSD datatype; "long" for an id, "string" for the code of a role.
    public record Value(String column, String type, String text) {}

    // One of act and open has a value.
    public record Step(Resource account, String username, Optional<Act> act, Optional<Open> open) {}

    public record Act(Resource action, long target, String outcome, List<String> messages) {}

    public record Open(Resource view, Optional<String> search, List<List<String>> rows, String emptyMessage) {}

    private final Knowledge knowledge;
    private final Relational relational;
    private final Slice slice;
    private final Model data;

    public ScenarioReader(Knowledge knowledge, Relational relational, Slice slice, Model data) {
        this.knowledge = knowledge;
        this.relational = relational;
        this.slice = slice;
        this.data = data;
    }

    public boolean isGenerated(Scenarios.Scenario scenario) {
        return scenario.steps().stream().allMatch(step -> switch (step) {
            case Scenarios.Act act -> slice.actions().contains(act.action());
            case Scenarios.Open open -> slice.views().contains(open.view());
        });
    }

    public Scenario scenario(Scenarios.Scenario scenario) {
        var results = Scenarios.run(knowledge, data, scenario, NOW);
        var all = ModelFactory.createDefaultModel().add(data).add(scenario.given());
        var steps = IntStream.range(0, results.size()).mapToObj(i -> step(scenario.steps().get(i), results.get(i), all)).toList();
        return new Scenario(scenario.iri().getLocalName(), scenario.name(), scenario.basedOn(), rows(scenario.given()), steps);
    }

    // The rows of some data, each after the rows that it can refer to.
    public List<Row> rows(Model data) {
        return data.listSubjects().toList().stream()
                .sorted(Comparator.comparing((Resource r) -> relational.tables().indexOf(table(r))).thenComparing(Resource::getURI))
                .map(this::row).toList();
    }

    // The property that an account signs in by.
    public static Property signIn(Knowledge knowledge, Relational relational) {
        var account = knowledge.accountClass().orElseThrow();
        return relational.mapped(account, SIGN_IN).map(node -> node.as(Property.class))
                .orElseThrow(() -> new Unsupported("The mapping names no map:signIn for " + account));
    }

    private Step step(Scenarios.Step step, Scenarios.Result result, Model all) {
        var account = step.account().orElseThrow(() -> new Unsupported("A step without an account: not generated yet")).inModel(all);
        var property = signIn(knowledge, relational);
        var username = text(account, property).orElseThrow(() -> new Unsupported("The account " + account + " has no " + property));
        return switch (step) {
            case Scenarios.Act act -> {
                var action = inModel(act.action());
                var target = act.target().orElseThrow(() -> new Unsupported("An action without a target: not generated yet (" + action + ")"));
                yield new Step(account, username, Optional.of(new Act(action, id(target), kind(result), messages(result))), Optional.empty());
            }
            case Scenarios.Open open -> {
                var view = inModel(open.view());
                if (!view.hasProperty(SEARCH_ON) && open.search().isPresent())
                    throw new Unsupported("A scenario searches in a view without a search: " + view);
                var search = view.hasProperty(SEARCH_ON) ? open.search().or(() -> Optional.of("")) : Optional.<String>empty();
                yield new Step(account, username, Optional.empty(), Optional.of(open(view, search, result)));
            }
        };
    }

    private static Open open(Resource view, Optional<String> search, Scenarios.Result result) {
        if (!(result instanceof Scenarios.Rows rows)) throw new Unsupported("A view that gives no rows: not generated yet (" + result + ")");
        var now = DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(NOW);
        return new Open(view, search, rows.values().stream().map(values -> values.stream().map(v -> v.equals(now) ? NOW_MARK : v).toList()).toList(),
                rows.emptyMessage());
    }

    private static String kind(Scenarios.Result result) {
        return switch (result) {
            case Scenarios.Outcome outcome -> outcome.status().name();
            case Scenarios.Failure failure -> failure.kind().name();
            default -> throw new IllegalStateException("An action gave " + result);
        };
    }

    // The messages that the stack may show: for an action that is done, its confirmation or an empty text.
    private static List<String> messages(Scenarios.Result result) {
        if (!(result instanceof Scenarios.Outcome outcome)) return List.of();
        return outcome.messages().isEmpty() ? List.of("") : outcome.messages();
    }

    private Row row(Resource resource) {
        var table = table(resource);
        var values = statements(resource).stream().filter(s -> !s.getPredicate().equals(RDF.type)).map(s -> {
            var column = table.column(s.getPredicate())
                    .orElseThrow(() -> new Unsupported("Given data: " + s.getPredicate() + " is not a column of " + table.name()));
            return value(column, s.getObject());
        });
        var id = digits(resource).stream().map(digits -> new Value("id", "long", digits));
        return new Row(table.name(), Stream.concat(id, values).toList());
    }

    private Table table(Resource resource) {
        return relational.table(resource.getPropertyResourceValue(RDF.type));
    }

    private Value value(Relational.Column column, RDFNode node) {
        if (column.roles()) return new Value(column.name(), "string", string(inModel(node.asResource()), CODE));
        if (column.reference()) return new Value(column.name(), "long", String.valueOf(id(node.asResource())));
        var literal = node.asLiteral();
        return new Value(column.name(), literal.getDatatypeURI().replaceFirst("^.*#", ""), literal.getLexicalForm());
    }

    // A resource of the test data has the id of its row at the end of its name: d:thing-902 is 902.
    public static long id(Resource resource) {
        return digits(resource).map(Long::parseLong).orElseThrow(() -> new Unsupported("No id at the end of the name of " + resource));
    }

    private static Optional<String> digits(Resource resource) {
        return Optional.of(resource.getLocalName().replaceFirst("^.*?(\\d*)$", "$1")).filter(digits -> !digits.isEmpty());
    }

    // A resource that another model names, with what the domain model says about it.
    private Resource inModel(Resource resource) {
        return resource.inModel(relational.model());
    }
}

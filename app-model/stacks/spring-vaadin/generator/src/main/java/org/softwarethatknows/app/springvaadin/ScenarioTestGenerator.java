package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.springvaadin.Templates.escape;
import static org.softwarethatknows.app.springvaadin.Templates.lowerFirst;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.XSD;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.Unsupported;

// The test of the scenarios for the stack: the reference engine runs each scenario, and its results are
// the expected results of the test, which does the same steps on the generated services and queries, on
// the same test data.
//
// A scenario is in the test when the slice has every view and action of its steps. A step signs in the
// account by the property that map:signIn names, then calls the service of the action or the query of
// the view. The rows of a view are compared without their id; a date and time that the stack wrote
// during the test stands for the engine's time of the action ($now). For a refused action the stack
// shows one of the messages of the engine. Between scenarios, the test puts the stored data back as it
// was.
final class ScenarioTestGenerator {

    // The time of the actions for the engine: after every time in the test data.
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);
    private static final String NOW_MARK = "{now}";
    private static final Property SIGN_IN = Relational.term("signIn");

    // What the template writes; the arguments of an insert are Java.
    record Test(List<String> tables, List<Bean> beans, List<Method> methods, List<String> notGenerated) {}

    record Bean(String feature, String type, String name) {}

    record Method(String name, String label, List<String> basedOn, List<Insert> given, List<Step> steps) {}

    record Insert(String table, List<Value> values) {}

    record Value(String column, String argument) {}

    record Step(String username, Optional<Act> act, Optional<Open> open) {}

    record Act(String service, String method, long target, String outcome, List<String> messages) {}

    record Open(String query, Optional<String> search, List<Row> rows) {}

    record Row(List<String> values) {}

    private final Knowledge knowledge;
    private final Relational relational;
    private final ModelReader reader;
    private final Slice slice;
    private final Model data;
    private final Map<String, Bean> beans = new TreeMap<>();

    ScenarioTestGenerator(Knowledge knowledge, Relational relational, ModelReader reader, Slice slice, Model data) {
        this.knowledge = knowledge;
        this.relational = relational;
        this.reader = reader;
        this.slice = slice;
        this.data = data;
    }

    // The test, by its path in the project.
    Map<String, String> files(List<Scenarios.Scenario> scenarios) {
        var generated = scenarios.stream().collect(Collectors.partitioningBy(this::isGenerated));
        var methods = generated.get(true).stream().map(this::method).toList();
        var test = new Test(relational.tables().stream().map(Table::name).toList(), List.copyOf(beans.values()), methods,
                generated.get(false).stream().map(Scenarios.Scenario::name).toList());
        var base = reader.basePackage();
        return Map.of("src/test/java/" + base.replace('.', '/') + "/ModelScenariosTest.java",
                Templates.render("ModelScenariosTest", test, Map.of("base", base, "now", NOW_MARK)));
    }

    private boolean isGenerated(Scenarios.Scenario scenario) {
        return scenario.steps().stream().allMatch(step -> switch (step) {
            case Scenarios.Act act -> slice.actions().contains(act.action());
            case Scenarios.Open open -> slice.views().contains(open.view());
        });
    }

    private Method method(Scenarios.Scenario scenario) {
        var results = Scenarios.run(knowledge, data, scenario, NOW);
        var all = ModelFactory.createDefaultModel().add(data).add(scenario.given());
        var given = scenario.given().listSubjects().toList().stream()
                .sorted(Comparator.comparing((Resource r) -> relational.tables().indexOf(table(r))).thenComparing(Resource::getURI))
                .map(this::insert).toList();
        var steps = IntStream.range(0, results.size()).mapToObj(i -> step(scenario.steps().get(i), results.get(i), all)).toList();
        return new Method(scenario.iri().getLocalName(), scenario.name(), scenario.basedOn(), given, steps);
    }

    private Step step(Scenarios.Step step, Scenarios.Result result, Model all) {
        var username = username(step.account().orElseThrow(() -> new Unsupported("A step without an account: not generated yet")), all);
        return switch (step) {
            case Scenarios.Act act -> {
                var action = inModel(act.action());
                var target = act.target().orElseThrow(() -> new Unsupported("An action without a target: not generated yet (" + action + ")"));
                yield new Step(username, Optional.of(new Act(bean(action, action.getLocalName() + "Service"),
                        lowerFirst(action.getLocalName()), id(target), kind(result), messages(result))), Optional.empty());
            }
            case Scenarios.Open open -> {
                var view = inModel(open.view());
                if (!view.hasProperty(SEARCH_ON) && open.search().isPresent())
                    throw new Unsupported("A scenario searches in a view without a search: " + view);
                var search = view.hasProperty(SEARCH_ON) ? open.search().or(() -> Optional.of("")) : Optional.<String>empty();
                yield new Step(username, Optional.empty(), Optional.of(new Open(bean(view, reader.name(view) + "Query"), search, rows(result))));
            }
        };
    }

    // The field of the test for a service or a query.
    private String bean(Resource part, String type) {
        var name = lowerFirst(type);
        beans.put(type, new Bean(reader.feature(part), type, name));
        return name;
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

    private static List<Row> rows(Scenarios.Result result) {
        if (!(result instanceof Scenarios.Rows rows)) throw new Unsupported("A view that gives no rows: not generated yet (" + result + ")");
        var now = DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(NOW);
        return rows.values().stream().map(values -> new Row(values.stream().map(v -> v.equals(now) ? NOW_MARK : v).toList())).toList();
    }

    // The account signs in by the value of the property that map:signIn names on its class.
    private String username(Resource account, Model all) {
        var property = relational.mapped(knowledge.accountClass().orElseThrow(), SIGN_IN).map(node -> node.as(Property.class))
                .orElseThrow(() -> new Unsupported("The mapping names no map:signIn for " + knowledge.accountClass().orElseThrow()));
        return text(account.inModel(all), property).orElseThrow(() -> new Unsupported("The account " + account + " has no " + property));
    }

    // --- given data ---

    private Insert insert(Resource resource) {
        var table = table(resource);
        var values = statements(resource).stream().filter(s -> !s.getPredicate().equals(RDF.type)).map(s -> {
            var column = table.column(s.getPredicate())
                    .orElseThrow(() -> new Unsupported("Given data: " + s.getPredicate() + " is not a column of " + table.name()));
            return new Value(column.name(), argument(column, s.getObject()));
        });
        return new Insert(table.name(), Stream.concat(Stream.of(new Value("id", id(resource) + "L")), values).toList());
    }

    private Table table(Resource resource) {
        return relational.table(resource.getPropertyResourceValue(RDF.type));
    }

    private String argument(Relational.Column column, RDFNode node) {
        if (column.roles()) return "\"" + escape(string(inModel(node.asResource()), CODE)) + "\"";
        if (column.reference()) return id(node.asResource()) + "L";
        var value = node.asLiteral().getLexicalForm();
        return switch (node.asLiteral().getDatatype().getURI().substring(XSD.getURI().length())) {
            case "string" -> "\"" + escape(value) + "\"";
            case "integer", "int", "boolean" -> value;
            case "dateTime" -> "LocalDateTime.parse(\"" + value + "\")";
            default -> throw new Unsupported("Given data: a value of type " + node.asLiteral().getDatatypeURI());
        };
    }

    // A resource of the test data has the id of its row at the end of its name: d:thing-902 is 902.
    static long id(Resource resource) {
        var digits = resource.getLocalName().replaceFirst("^.*?(\\d*)$", "$1");
        if (digits.isEmpty()) throw new Unsupported("No id at the end of the name of " + resource);
        return Long.parseLong(digits);
    }

    // A resource that another model names, with what the domain model says about it.
    private Resource inModel(Resource resource) {
        return resource.inModel(relational.model());
    }
}

package org.softwarethatknows.app.core;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

// The scenarios of a model (core/vocabulary/scenario.ttl), and their expected results: the reference
// engine runs the steps of a scenario on the test data, and its result of each step is what every
// stack must give. It knows the vocabulary and nothing about a domain.
public final class Scenarios {

    public static final String SC = "https://example.org/scenario#";
    static final Resource SCENARIO = ResourceFactory.createResource(SC + "Scenario");
    static final Property USE_CASE = ResourceFactory.createProperty(SC, "useCase");
    static final Property STEPS = ResourceFactory.createProperty(SC, "steps");
    static final Property BASED_ON = ResourceFactory.createProperty(SC, "basedOn");
    public static final Property SHOWS = ResourceFactory.createProperty(SC, "shows");
    static final Property GIVEN_FOR = ResourceFactory.createProperty(SC, "givenFor");
    static final Property AS = ResourceFactory.createProperty(SC, "as");
    static final Property DO = ResourceFactory.createProperty(SC, "do");
    static final Property ON = ResourceFactory.createProperty(SC, "on");
    static final Property OPEN = ResourceFactory.createProperty(SC, "open");
    static final Property SEARCH = ResourceFactory.createProperty(SC, "search");

    /** One account does an action on a target, or opens a view with a search text. */
    public sealed interface Step {
        Resource account();
    }

    public record Act(Resource account, Resource action, Optional<Resource> target) implements Step {}

    public record Open(Resource account, Resource view, Optional<String> search) implements Step {}

    /** The data of the scenario is the test data and the given resources, which only it has. */
    public record Scenario(Resource iri, String name, String useCase, List<String> basedOn, Model given, List<Step> steps) {}

    /** The result of a step, as the engine gives it. */
    public sealed interface Result {}

    /** The columns of the view, its rows, each with the values of its columns, and its text for no row. */
    public record Rows(List<String> columns, List<List<String>> values, String emptyMessage) implements Result {}

    /** The action was done or refused, with the messages for the person. */
    public record Outcome(Engine.Status status, List<String> messages) implements Result {}

    /** The step is an error of the caller, not an outcome for the person. */
    public record Failure(Kind kind) implements Result {}

    public enum Kind { DENIED, NOT_FOUND, PRECONDITION_FAILED }

    // The scenarios of a file; the knowledge gives the ids of their use cases.
    public static List<Scenario> load(Knowledge knowledge, Model model) {
        return model.listSubjectsWithProperty(RDF.type, SCENARIO).toList().stream()
                .map(iri -> scenario(knowledge, model, iri))
                .sorted(Comparator.comparing(Scenario::useCase).thenComparing(Scenario::name))
                .toList();
    }

    // A new engine for each scenario: the steps of one scenario change the data of no other.
    public static List<Result> run(Knowledge knowledge, Model data, Scenario scenario, LocalDateTime now) {
        var engine = new Engine(knowledge, ModelFactory.createDefaultModel().add(data).add(scenario.given()));
        return scenario.steps().stream().map(step -> result(engine, step, now)).toList();
    }

    private static Result result(Engine engine, Step step, LocalDateTime now) {
        try {
            return switch (step) {
                case Act act -> {
                    var outcome = engine.act(act.action(), act.account(), act.target().orElse(null), Map.of(), now);
                    yield new Outcome(outcome.status(), outcome.messages());
                }
                case Open open -> {
                    var table = engine.view(open.view(), open.account(), open.search().orElse(null));
                    yield new Rows(table.columns(), table.rows().stream().map(Engine.Row::values).toList(), table.emptyMessage());
                }
            };
        } catch (Engine.Denied denied) {
            return new Failure(Kind.DENIED);
        } catch (Engine.NotFound notFound) {
            return new Failure(Kind.NOT_FOUND);
        } catch (Engine.PreconditionFailed failed) {
            return new Failure(Kind.PRECONDITION_FAILED);
        }
    }

    private static Scenario scenario(Knowledge knowledge, Model model, Resource iri) {
        var useCase = knowledge.model().wrapAsResource(iri.getRequiredProperty(USE_CASE).getResource().asNode());
        var steps = iri.getRequiredProperty(STEPS).getList().asJavaList().stream()
                .map(RDFNode::asResource)
                .map(Scenarios::step)
                .toList();
        var basedOn = iri.listProperties(BASED_ON).toList().stream().map(s -> s.getString()).sorted().toList();
        return new Scenario(iri, iri.getRequiredProperty(RDFS.label).getString(),
                useCase.getRequiredProperty(Vocabulary.ID).getString(), basedOn, given(model, iri), steps);
    }

    private static Step step(Resource step) {
        var account = step.getRequiredProperty(AS).getResource();
        if (step.hasProperty(DO))
            return new Act(account, step.getRequiredProperty(DO).getResource(),
                    Optional.ofNullable(step.getPropertyResourceValue(ON)));
        if (step.hasProperty(OPEN))
            return new Open(account, step.getRequiredProperty(OPEN).getResource(),
                    Optional.ofNullable(step.getProperty(SEARCH)).map(s -> s.getString()));
        throw new IllegalArgumentException("A step neither does an action nor opens a view: " + step);
    }

    // The resources given for the scenario, with their statements but without sc:givenFor.
    private static Model given(Model model, Resource scenario) {
        var given = ModelFactory.createDefaultModel();
        model.listSubjectsWithProperty(GIVEN_FOR, scenario).forEach(resource -> resource.listProperties().toList().stream()
                .filter(statement -> !statement.getPredicate().equals(GIVEN_FOR))
                .forEach(given::add));
        return given;
    }

    // A scenario and its results as text, for a person to read: each step, and below it its result.
    public static String text(Scenario scenario, List<Result> results) {
        var text = new StringBuilder(scenario.iri().getLocalName()).append("\n");
        for (int i = 0; i < results.size(); i++)
            text.append("  ").append(text(scenario.steps().get(i))).append("\n")
                    .append(text(results.get(i)).indent(4));
        return text.toString();
    }

    private static String text(Step step) {
        return step.account().getLocalName() + switch (step) {
            case Act act -> " does " + act.action().getLocalName() + act.target().map(t -> " on " + t.getLocalName()).orElse("");
            case Open open -> " opens " + open.view().getLocalName() + open.search().map(s -> " and searches \"" + s + "\"").orElse("");
        };
    }

    private static String text(Result result) {
        return switch (result) {
            case Outcome outcome -> outcome.status() + ": " + String.join(" / ", outcome.messages());
            case Failure failure -> failure.kind().toString();
            case Rows rows when rows.values().isEmpty() -> String.join(" | ", rows.columns()) + "\n(no row) " + rows.emptyMessage();
            case Rows rows -> Stream.concat(Stream.of(rows.columns()), rows.values().stream())
                    .map(row -> String.join(" | ", row)).collect(Collectors.joining("\n"));
        };
    }
}

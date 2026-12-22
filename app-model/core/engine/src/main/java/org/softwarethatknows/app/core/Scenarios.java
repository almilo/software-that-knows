package org.softwarethatknows.app.core;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    static final Property GIVEN_FOR = ResourceFactory.createProperty(SC, "givenFor");
    static final Property AS = ResourceFactory.createProperty(SC, "as");
    static final Property DO = ResourceFactory.createProperty(SC, "do");
    static final Property ON = ResourceFactory.createProperty(SC, "on");
    static final Property OPEN = ResourceFactory.createProperty(SC, "open");
    static final Property SEARCH = ResourceFactory.createProperty(SC, "search");
    static final Property USE_CASE_ID = ResourceFactory.createProperty(Vocabulary.APP, "id");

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

    /** The rows of the view, each with the values of its columns. */
    public record Rows(List<List<String>> values) implements Result {}

    /** The action was done, refused or invalid, with the messages for the person. */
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
                case Open open -> new Rows(engine.view(open.view(), open.account(), open.search().orElse(null)).rows().stream()
                        .map(Engine.Row::values)
                        .toList());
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
                useCase.getRequiredProperty(USE_CASE_ID).getString(), basedOn, given(model, iri), steps);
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
}

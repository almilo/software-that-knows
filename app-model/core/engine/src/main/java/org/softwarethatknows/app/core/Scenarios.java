package org.softwarethatknows.app.core;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;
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
    static final Property UNDER = ResourceFactory.createProperty(SC, "under");
    static final Property WITH = ResourceFactory.createProperty(SC, "with");
    static final Property OPEN = ResourceFactory.createProperty(SC, "open");
    static final Property SEARCH = ResourceFactory.createProperty(SC, "search");

    /** One account does an action on a target, or opens a view with a search text. Without sign-in: no account. */
    public sealed interface Step {
        Optional<Resource> account();
    }

    // under: the row that the target is reached through. inputs: what the person enters, in the order of the form.
    public record Act(Optional<Resource> account, Resource action, Optional<Resource> target, Optional<Resource> under,
            Map<Property, RDFNode> inputs) implements Step {}

    // on: the row of details, or the target of an action whose form opens.
    public record Open(Optional<Resource> account, Resource view, Optional<String> search, Optional<Resource> on,
            Optional<Resource> under) implements Step {}

    /** The data of the scenario is the test data and the given resources, which only it has. */
    public record Scenario(Resource iri, String name, String useCase, List<String> basedOn, Model given, List<Step> steps) {}

    /** The result of a step, as the engine gives it. */
    public sealed interface Result {}

    /** The columns of the view, its rows, each with the values of its columns, and its text for no row. */
    public record Rows(List<String> columns, List<List<String>> values, String emptyMessage) implements Result {}

    /** The page of one row, after a step that opens it. */
    public record Shown(Engine.Page page) implements Result {}

    /** The form of an action before the person enters something. */
    public record Empty(Engine.Form form) implements Result {}

    /** The action was done or refused, with the messages for the person, those on fields, and the page after it. */
    public record Outcome(Engine.Status status, List<String> messages, Map<String, String> errors, Optional<Engine.Page> opens) implements Result {}

    /** The step is an error of the caller, not an outcome for the person; the text is for a page that does not exist. */
    public record Failure(Kind kind, String text) implements Result {}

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
        return scenario.steps().stream().map(step -> result(knowledge, engine, step, now)).toList();
    }

    private static Result result(Knowledge knowledge, Engine engine, Step step, LocalDateTime now) {
        var account = step.account().orElse(null);
        try {
            return switch (step) {
                case Act act -> {
                    var inputs = act.inputs().entrySet().stream().collect(Collectors.toMap(input -> input.getKey().getLocalName(), Map.Entry::getValue));
                    var outcome = engine.act(act.action(), account, act.target().orElse(null), act.under().orElse(null), inputs, now);
                    yield new Outcome(outcome.status(), outcome.messages(), outcome.errors(), outcome.opens());
                }
                case Open open when knowledge.details(open.view()).isPresent() -> new Shown(engine.details(open.view(), account, open.on().orElse(null)));
                case Open open when knowledge.isAction(open.view()) ->
                        new Empty(engine.form(open.view(), account, open.on().orElse(null), open.under().orElse(null), now));
                case Open open -> {
                    var table = engine.view(open.view(), account, open.search().orElse(null));
                    yield table.opens().isPresent() ? new Shown(table.opens().get()) : new Rows(table.columns(), table.rows().stream().map(Engine.Row::values).toList(), table.emptyMessage());
                }
            };
        } catch (Engine.Denied denied) {
            return new Failure(Kind.DENIED, "");
        } catch (Engine.NotFound notFound) {
            return new Failure(Kind.NOT_FOUND, notFound.text());
        } catch (Engine.PreconditionFailed failed) {
            return new Failure(Kind.PRECONDITION_FAILED, "");
        }
    }

    private static Scenario scenario(Knowledge knowledge, Model model, Resource iri) {
        var useCase = knowledge.model().wrapAsResource(iri.getRequiredProperty(USE_CASE).getResource().asNode());
        var steps = iri.getRequiredProperty(STEPS).getList().asJavaList().stream()
                .map(RDFNode::asResource)
                .map(step -> step(knowledge, step))
                .toList();
        var basedOn = iri.listProperties(BASED_ON).toList().stream().map(s -> s.getString()).sorted().toList();
        return new Scenario(iri, iri.getRequiredProperty(RDFS.label).getString(),
                useCase.getRequiredProperty(Vocabulary.ID).getString(), basedOn, given(model, iri), steps);
    }

    private static Step step(Knowledge knowledge, Resource step) {
        var account = Rdf.resource(step, AS);
        if (account.isEmpty() && knowledge.accountClass().isPresent()) throw new IllegalArgumentException("A step without sc:as: " + step);
        if (step.hasProperty(DO)) {
            var action = step.getRequiredProperty(DO).getResource();
            return new Act(account, action, Rdf.resource(step, ON), Rdf.resource(step, UNDER), inputs(knowledge.action(action), step));
        }
        if (step.hasProperty(OPEN))
            return new Open(account, step.getRequiredProperty(OPEN).getResource(),
                    Optional.ofNullable(step.getProperty(SEARCH)).map(s -> s.getString()), Rdf.resource(step, ON), Rdf.resource(step, UNDER));
        throw new IllegalArgumentException("A step neither does an action nor opens a view: " + step);
    }

    // The values of sc:with, in the order of the form.
    private static Map<Property, RDFNode> inputs(Knowledge.Action action, Resource step) {
        var entered = Rdf.resource(step, WITH).map(Rdf::statements).orElse(List.of());
        entered.stream().map(Statement::getPredicate).filter(property -> !action.inputs().contains(property)).findFirst().ifPresent(property -> {
            throw new IllegalArgumentException(property + " is not an input of " + action.iri());
        });
        var inputs = new LinkedHashMap<Property, RDFNode>();
        for (var input : action.inputs())
            entered.stream().filter(value -> value.getPredicate().equals(input)).findFirst().ifPresent(value -> inputs.put(input, value.getObject()));
        return inputs;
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
        return repeated(text.toString());
    }

    // A letter that repeats more than 20 times is written once, with the number: x{255}.
    private static String repeated(String text) {
        return Pattern.compile("(\\w)\\1{20,}").matcher(text).replaceAll(match -> match.group(1) + "{" + match.group().length() + "}");
    }

    private static String text(Step step) {
        return step.account().map(Resource::getLocalName).orElse("anyone") + switch (step) {
            case Act act -> " does " + act.action().getLocalName() + on(act.target(), act.under()) + act.inputs().entrySet().stream()
                    .map(input -> "\n    " + input.getKey().getLocalName() + ": " + shown(input.getValue())).collect(Collectors.joining());
            case Open open -> " opens " + open.view().getLocalName() + on(open.on(), open.under())
                    + open.search().map(s -> " and searches \"" + s + "\"").orElse("");
        };
    }

    private static String on(Optional<Resource> target, Optional<Resource> under) {
        return target.map(t -> " on " + t.getLocalName()).orElse("") + under.map(u -> " of " + u.getLocalName()).orElse("");
    }

    private static String shown(RDFNode value) {
        return value.isLiteral() ? "\"" + value.asLiteral().getLexicalForm() + "\"" : value.asResource().getLocalName();
    }

    private static String text(Result result) {
        return switch (result) {
            case Outcome outcome -> outcome.status() + (outcome.messages().isEmpty() ? "" : ": " + String.join(" / ", outcome.messages()))
                    + outcome.errors().entrySet().stream().map(error -> "\n  " + error.getKey() + ": " + error.getValue()).collect(Collectors.joining())
                    + outcome.opens().map(page -> "\n" + text(page)).orElse("");
            case Failure failure -> failure.kind() + (failure.text().isEmpty() ? "" : ": " + failure.text());
            case Shown shown -> text(shown.page());
            case Empty empty -> "form" + (empty.form().target().fields().isEmpty() ? "" : "\n" + content(empty.form().target())) + empty.form().inputs().stream()
                    .map(input -> "\n  [" + input.name() + "]" + (input.value().isEmpty() ? "" : " " + input.value())
                            + (input.choices().isEmpty() ? "" : " one of " + String.join(", ", input.choices()))).collect(Collectors.joining());
            case Rows rows when rows.values().isEmpty() -> String.join(" | ", rows.columns()) + "\n(no row) " + rows.emptyMessage();
            case Rows rows -> Stream.concat(Stream.of(rows.columns()), rows.values().stream())
                    .map(row -> String.join(" | ", row)).collect(Collectors.joining("\n"));
        };
    }

    // A page as text: its name, its values, and below them the rows of each section.
    private static String text(Engine.Page page) {
        return "page " + page.part().getLocalName() + (page.fields().isEmpty() ? "" : "\n" + content(page));
    }

    private static String content(Engine.Page page) {
        return Stream.concat(Stream.of(page.fields().stream().map(field -> field.name() + ": " + field.value()).collect(Collectors.joining(" | "))),
                page.sections().stream().flatMap(section -> Stream.concat(section.label().stream(),
                        section.rows().isEmpty() ? Stream.of(section.emptyText()).filter(text -> !text.isEmpty())
                                : section.rows().stream().map(Scenarios::content))))
                .collect(Collectors.joining("\n")).indent(2).stripTrailing();
    }
}

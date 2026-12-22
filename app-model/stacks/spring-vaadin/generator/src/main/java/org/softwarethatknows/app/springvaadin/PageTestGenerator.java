package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.ofShape;
import static org.softwarethatknows.app.core.Rdf.propertyName;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.springvaadin.Templates.escape;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.XSD;
import org.softwarethatknows.app.core.Engine;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.ScenarioReader;
import org.softwarethatknows.app.relational.Slice;
import org.softwarethatknows.app.relational.Unsupported;

// The test of the scenarios for the pages of an application without sign-in. The reference engine runs each
// scenario; the test does the same steps on the pages, as a person does, and compares what they show.
//
// How a page shows a row (the templates do the same): the values of the row, then for each part its label and
// its rows. A row of a page is a title and "Name: value" lines; a row in that row, or in a form, is one line.
final class PageTestGenerator {

    // The day of the actions for the engine; the test has its own day.
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);
    private static final String TODAY_MARK = "{today}";

    // statements: Java.
    record Method(String name, String label, List<String> basedOn, List<String> statements) {}

    record Test(List<Method> methods, List<String> notGenerated) {}

    private final Knowledge knowledge;
    private final Model model;
    private final PageReader reader;
    private final Slice slice;
    private final Model data;

    PageTestGenerator(Knowledge knowledge, PageReader reader, Slice slice, Model data) {
        this.knowledge = knowledge;
        this.model = knowledge.model();
        this.reader = reader;
        this.slice = slice;
        this.data = data;
    }

    // The test, by its path in the project.
    Map<String, String> files(List<Scenarios.Scenario> scenarios) {
        var generated = scenarios.stream().collect(Collectors.partitioningBy(this::isGenerated));
        var test = new Test(generated.get(true).stream().map(this::method).toList(), generated.get(false).stream().map(Scenarios.Scenario::name).toList());
        var common = new HashMap<>(reader.common());
        common.put("today", TODAY_MARK);
        return Map.of("src/test/java/" + reader.basePackage().replace('.', '/') + "/ModelScenariosTest.java", Templates.render("PageScenariosTest", test, common));
    }

    // Every page of the steps, and every page that a step opens after it, is in the slice.
    private boolean isGenerated(Scenarios.Scenario scenario) {
        return scenario.steps().stream().allMatch(step -> switch (step) {
            case Scenarios.Act act -> slice.actions().contains(act.action()) && isGenerated(act.action(), NEXT);
            case Scenarios.Open open -> slice.views().contains(open.view()) && isGenerated(open.view(), OPENS) || slice.actions().contains(open.view());
        });
    }

    private boolean isGenerated(Resource part, Property page) {
        return resource(part.inModel(model), page).map(slice.views()::contains).orElse(true);
    }

    private Method method(Scenarios.Scenario scenario) {
        if (!scenario.given().isEmpty()) throw new Unsupported("Given data of a scenario for pages: not generated yet (" + scenario.name() + ")");
        var results = Scenarios.run(knowledge, data, scenario, NOW);
        return new Method(scenario.iri().getLocalName(), scenario.name(), scenario.basedOn(), IntStream.range(0, results.size()).boxed()
                .flatMap(i -> statements(scenario.steps().get(i), results.get(i)).stream()).toList());
    }

    private List<String> statements(Scenarios.Step step, Scenarios.Result result) {
        return switch (step) {
            case Scenarios.Act act -> {
                var action = act.action().inModel(model);
                var open = call("open", path(action, act.target(), act.under()));
                if (result instanceof Scenarios.Failure failure) yield List.of(open, call("assertTexts", failure.text()));
                var inputs = act.inputs().entrySet().stream().map(input -> enter(input.getKey(), input.getValue()));
                yield concat(Stream.of(open), inputs, Stream.of(call("click", text(action, SUBMIT_TEXT).orElse(label(action)))), shown((Scenarios.Outcome) result));
            }
            case Scenarios.Open open when result instanceof Scenarios.Failure failure ->
                    List.of(call("open", path(open.view().inModel(model), open.on(), open.under())), call("assertTexts", failure.text()));
            case Scenarios.Open open when result instanceof Scenarios.Empty empty -> concat(
                    Stream.of(call("open", path(open.view().inModel(model), open.on(), open.under())), call("assertTexts", formTexts(empty.form().target()))),
                    empty.form().inputs().stream().map(input -> call("assertField", concat(Stream.of(input.name(), input.value()), input.choices().stream()))));
            case Scenarios.Open open when open.view().inModel(model).hasProperty(SEARCH_TEXT) -> {
                var view = open.view().inModel(model);
                var field = text(view, SEARCH_LABEL).orElse("Search");
                yield concat(Stream.of(call("open", path(view, Optional.empty(), Optional.empty())), call("enterText", field, open.search().orElse("")),
                        call("click", string(view, SEARCH_TEXT))), found(field, result));
            }
            case Scenarios.Open open -> List.of(call("open", path(open.view().inModel(model), open.on(), open.under())),
                    call("assertTexts", pageTexts(((Scenarios.Shown) result).page())));
        };
    }

    private Stream<String> found(String field, Scenarios.Result result) {
        return switch (result) {
            case Scenarios.Shown shown -> Stream.of(call("assertTexts", pageTexts(shown.page())));
            case Scenarios.Rows rows when rows.values().isEmpty() -> Stream.of("assertNoRows();", errors(Map.of(field, rows.emptyMessage())));
            case Scenarios.Rows rows -> Stream.of(errors(Map.of()), "assertRows(List.of("
                    + rows.values().stream().map(row -> "\n\t\t\t\tList.of(" + literals(row) + ")").collect(Collectors.joining(",")) + "));");
            default -> throw new IllegalStateException("A search gave " + result);
        };
    }

    private Stream<String> shown(Scenarios.Outcome outcome) {
        return Stream.concat(Stream.of(call("assertNotifications", outcome.messages())),
                outcome.opens().map(page -> call("assertTexts", pageTexts(page))).or(() -> Optional.of(errors(outcome.errors()))).stream());
    }

    private String enter(Property input, RDFNode value) {
        var name = propertyName(model, input);
        if (value.equals(TODAY)) return call("enterDate", name, TODAY_MARK);
        var entered = value.isLiteral() ? value.asLiteral().getLexicalForm()
                : string(value.asResource().inModel(data), ofShape(model, input, SH_CLASS).orElseThrow().asResource().getPropertyResourceValue(DISPLAYED_BY).as(Property.class));
        if (ofShape(model, input, SH_CLASS).isPresent()) return call("choose", name, entered);
        if (!Rdf.datatype(model, input).equals(Optional.of(XSD.date.getURI()))) return call("enterText", name, entered);
        return call("enterDate", name, entered.isEmpty() ? "" : date().format(LocalDate.parse(entered)));
    }

    // The address of a page, with the ids of the rows.
    private String path(Resource part, Optional<Resource> row, Optional<Resource> under) {
        var shown = resource(part, SHOWS).or(() -> resource(part, TARGET));
        var above = resource(part, UNDER).map(link -> ofShape(model, link, SH_CLASS).orElseThrow().asResource());
        var path = with(with(reader.route(part), shown, row), above, under);
        if (path.contains(":")) throw new Unsupported("A scenario does not name every row of the address " + path);
        return path;
    }

    private String with(String path, Optional<Resource> entity, Optional<Resource> row) {
        if (entity.isEmpty() || row.isEmpty()) return path;
        return path.replace(":" + reader.idName(entity.get()), String.valueOf(ScenarioReader.id(row.get())));
    }

    // --- what a page shows ---

    private static List<String> pageTexts(Engine.Page page) {
        return concat(page.fields().stream().map(Engine.Field::value), page.sections().stream().flatMap(section -> texts(section, PageTestGenerator::cardTexts)));
    }

    private static Stream<String> cardTexts(Engine.Page row) {
        return concat(row.fields().stream().limit(1).map(Engine.Field::value), row.fields().stream().skip(1).map(PageTestGenerator::named),
                row.sections().stream().flatMap(section -> texts(section, PageTestGenerator::line))).stream();
    }

    private static List<String> formTexts(Engine.Page target) {
        return concat(target.fields().stream().map(PageTestGenerator::named), target.sections().stream().flatMap(section -> texts(section, PageTestGenerator::line)));
    }

    private static Stream<String> texts(Engine.Section section, Function<Engine.Page, Stream<String>> row) {
        return Stream.concat(section.label().stream(), section.rows().isEmpty() ? Stream.of(section.emptyText()).filter(text -> !text.isEmpty())
                : section.rows().stream().flatMap(row));
    }

    private static Stream<String> line(Engine.Page row) {
        return Stream.of(row.fields().stream().map(Engine.Field::value).collect(Collectors.joining(" — ")));
    }

    private static String named(Engine.Field field) {
        return field.name() + ": " + field.value();
    }

    // --- Java ---

    private DateTimeFormatter date() {
        return DateTimeFormatter.ofPattern(knowledge.model().listObjectsOfProperty(DATE_PATTERN).next().asLiteral().getString());
    }

    private String call(String method, String... arguments) {
        return call(method, List.of(arguments));
    }

    private String call(String method, List<String> arguments) {
        return method + "(" + literals(arguments) + ");";
    }

    private String errors(Map<String, String> errors) {
        return "assertErrors(Map.of(" + literals(errors.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .flatMap(error -> Stream.of(error.getKey(), error.getValue())).toList()) + "));";
    }

    private String literals(List<String> texts) {
        var today = knowledge.model().contains(null, DATE_PATTERN) ? date().format(NOW) : TODAY_MARK;
        return texts.stream().map(text -> "\"" + escape(text.replace(today, TODAY_MARK)) + "\"").collect(Collectors.joining(", "));
    }

    @SafeVarargs
    private static <T> List<T> concat(Stream<T>... streams) {
        return Stream.of(streams).flatMap(stream -> stream).toList();
    }
}

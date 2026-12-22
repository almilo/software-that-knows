package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.capital;
import static org.softwarethatknows.app.review.Html.esc;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Engine;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Scenarios;

// A scenario as an example that a person can repeat in the application: each step in words, and the
// result that the reference engine gives. The names of the data come from the shapes of the model: a
// resource has the first of its values (sh:order) as its name, with the second one if two have the same name.
final class Example {

    // The time of the actions; a row that has it shows "now".
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 9, 0);

    private final Knowledge knowledge;
    private final Model data;
    private final Scenarios.Scenario scenario;
    private final Model all;

    Example(Knowledge knowledge, Model data, Scenarios.Scenario scenario) {
        this.knowledge = knowledge;
        this.data = data;
        this.scenario = scenario;
        this.all = ModelFactory.createDefaultModel().add(data).add(scenario.given());
    }

    boolean shows(Resource item) {
        return scenario.iri().hasProperty(Scenarios.SHOWS, item);
    }

    String html() {
        var results = Scenarios.run(knowledge, data, scenario, NOW);
        var html = new StringBuilder("<div class=\"example\"><h4>" + esc(capital(scenario.name())) + "</h4>");
        if (!scenario.given().isEmpty())
            html.append("<p class=\"note\">The demo does not contain the data of this example: ").append(scenario.given().listSubjects().toList().stream()
                    .map(this::name).sorted().map(Names::quoted).collect(Collectors.joining(", "))).append(".</p>");
        html.append("<ol>");
        Resource account = null;
        for (int i = 0; i < results.size(); i++) {
            var step = scenario.steps().get(i);
            if (!step.account().equals(account)) html.append("<li>").append(signIn(step.account())).append("</li>");
            account = step.account();
            html.append("<li>").append(text(step)).append(text(results.get(i))).append("</li>");
        }
        return html.append("</ol></div>").toString();
    }

    // "Sign in: Username dora, Password dora."
    private String signIn(Resource account) {
        return "Sign in: " + values(account).filter(value -> value.getObject().isLiteral())
                .map(value -> esc(Rdf.propertyName(knowledge.model(), value.getPredicate())) + " <b>" + esc(value.getString()) + "</b>")
                .collect(Collectors.joining(", ")) + ".";
    }

    private String text(Scenarios.Step step) {
        return switch (step) {
            case Scenarios.Act act -> "Do " + label(act.action()) + act.target().map(target -> " on " + Names.quoted(name(target))).orElse("") + ".";
            case Scenarios.Open open -> "Open " + label(open.view())
                    + open.search().map(text -> text.isEmpty() ? " and clear the search" : " and search for “<b class=\"typed\">" + esc(text) + "</b>”").orElse("") + ".";
        };
    }

    private String label(Resource part) {
        return Names.quoted(Rdf.label(knowledge.model().getResource(part.getURI())));
    }

    private String text(Scenarios.Result result) {
        return switch (result) {
            case Scenarios.Outcome outcome -> " <span class=\"result\">The application " + (outcome.status() == Engine.Status.DONE ? "shows" : "refuses, and shows")
                    + " “" + esc(String.join(" / ", outcome.messages())) + "”</span>";
            case Scenarios.Failure failure -> " <span class=\"result\">" + switch (failure.kind()) {
                case DENIED -> "The application does not offer this to this account.";
                case NOT_FOUND -> "The application does not offer this row to this account.";
                case PRECONDITION_FAILED -> "The application gives an error.";
            } + "</span>";
            case Scenarios.Rows rows when rows.values().isEmpty() -> " <span class=\"result\">The list is empty, and shows “" + esc(rows.emptyMessage()) + "”</span>";
            case Scenarios.Rows rows -> " <div class=\"rows\"><table><thead>" + row("th", rows.columns()) + "</thead><tbody>"
                    + rows.values().stream().map(values -> row("td", values.stream().map(this::shown).toList())).collect(Collectors.joining()) + "</tbody></table></div>";
        };
    }

    private static String row(String cell, List<String> values) {
        return "<tr>" + values.stream().map(value -> "<" + cell + ">" + esc(value) + "</" + cell + ">").collect(Collectors.joining()) + "</tr>";
    }

    // A date and a time in the format of the model (app:dateTimePattern).
    private String shown(String value) {
        if (value.equals(NOW.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")))) return "now";
        if (!value.matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d(:\\d\\d)?")) return value;
        return Rdf.values(knowledge.model(), DATE_TIME_PATTERN).findFirst()
                .map(pattern -> LocalDateTime.parse(value).format(DateTimeFormatter.ofPattern(pattern.asLiteral().getString()))).orElse(value);
    }

    private String name(Resource resource) {
        var values = values(resource).toList();
        if (values.isEmpty()) return resource.getLocalName();
        var first = values.getFirst();
        if (first.getObject().isResource()) return name(first.getResource());
        var isUnique = subjects(all, first.getPredicate(), first.getObject()).count() == 1;
        return first.getString() + (isUnique || values.size() == 1 ? "" : " (" + values.get(1).getObject().asNode().getLiteralLexicalForm() + ")");
    }

    // The values of a resource of the data, in the order of the shapes of its entity.
    private Stream<Statement> values(Resource resource) {
        var stored = resource.inModel(all);
        return resources(stored, RDF.type).stream()
                .flatMap(entity -> subjects(knowledge.model(), SH_TARGET_CLASS, entity))
                .flatMap(shape -> resources(shape, SH_PROPERTY).stream())
                .filter(shape -> shape.hasProperty(SH_ORDER) && shape.getPropertyResourceValue(SH_PATH).isURIResource())
                .sorted(Comparator.comparing(shape -> shape.getProperty(SH_ORDER).getInt()))
                .map(shape -> stored.getProperty(shape.getPropertyResourceValue(SH_PATH).as(Property.class)))
                .filter(Objects::nonNull);
    }
}

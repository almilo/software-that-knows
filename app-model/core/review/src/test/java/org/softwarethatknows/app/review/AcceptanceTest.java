package org.softwarethatknows.app.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.FixtureTest;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Vocabulary;

// The acceptance, on the fixture of the core, with one more decision.
class AcceptanceTest {

    private static final String PREFIXES = """
            @prefix app: <https://example.org/app#> .
            @prefix ex: <https://example.org/fixture#> .
            @prefix prov: <http://www.w3.org/ns/prov#> .
            @prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .
            """;

    private static Model turtle(String text) {
        return ModelFactory.createDefaultModel().read(new StringReader(PREFIXES + text), "", "TTL");
    }

    private static Model model(String decision) {
        return ModelFactory.createDefaultModel().add(ComparisonTest.MODEL).add(turtle(decision));
    }

    private static Acceptance acceptance(String decision, String answers) {
        var model = model(decision);
        return acceptance(model, answers, new Comparison(model, FixtureTest.FIXTURE, Workbench.requirements(model, List.of("R-1", "R-2", "R-3"))));
    }

    private static Acceptance acceptance(Model model, String answers, Comparison comparison) {
        return new Acceptance(model, Rdf.read(List.of(FixtureTest.FIXTURE.resolve("data.ttl").toString())),
                Rdf.read(List.of(FixtureTest.FIXTURE.resolve("scenarios.ttl").toString())), turtle(answers), comparison);
    }

    private static final String DECISION = "ex:D-1 a app:Interpretation ; rdfs:label \"Units\" ; rdfs:comment \"At most 99.\" ; app:alternative \"No limit.\" .";

    private static String digest(String page, String item) {
        var found = Pattern.compile("data-item=\"https://example.org/fixture#" + item + "\" data-now=\"([0-9a-f]+)\"").matcher(page);
        assertTrue(found.find(), item);
        return found.group(1);
    }

    @Test
    void eachRequirementAndEachDecisionIsAnItemWithItsExamples() {
        var acceptance = acceptance(DECISION, "");
        assertEquals("0 of 4 items are confirmed.", acceptance.summary());
        var page = acceptance.html("acceptance.ttl");
        for (var text : List.of("At most 99.", "<h3>Other possible answers</h3><p>No limit.",
                "<li>Do «Take» on «drill»", "The application refuses, and shows “No unit of"))
            assertTrue(page.contains(text), text);
    }

    // The engine and the text generator give the same content each time, so a confirmation holds.
    @Test
    void aConfirmationHoldsUntilTheContentChanges() {
        var answer = "[] a app:Answer ; app:about ex:D-1 ; app:answer \"confirm\" ; app:seen \"" + digest(acceptance(DECISION, "").html(""), "D-1") + "\" .\n"
                + "[] a app:Answer ; app:about ex:R-2 ; app:answer \"question\" ; rdfs:comment \"Why two?\" ; app:seen \""
                + digest(acceptance(DECISION, "").html(""), "R-2") + "\" .";
        assertEquals("1 of 4 items are confirmed.\n  R-2 Take Item: awaiting answer: Why two?", acceptance(DECISION, answer).summary());
        assertEquals("0 of 4 items are confirmed.\n  R-2 Take Item: awaiting answer: Why two?\n  Units: changed after review",
                acceptance(DECISION.replace("99", "50"), answer).summary());
    }

    // Two technologies share the file of the answers, and each page shows only the decisions of its own.
    @Test
    void anAnswerForAnotherTechnologyStaysInTheResults() {
        var answer = "[] a app:Answer ; app:about ex:Elsewhere ; app:answer \"confirm\" ; app:by \"A\" ; app:seen \"0\" .";
        var page = acceptance(DECISION, answer).html("acceptance.ttl");
        assertTrue(page.contains("<i class=\"elsewhere\" data-item=\"https://example.org/fixture#Elsewhere\" data-answer=\"confirm\" data-by=\"A\""), page);
    }

    // Each link of the workbench has its place, in the same view or in the other one, and each source of a
    // sentence has its name for the bar. A sentence that comes from a decision shows the state of it.
    @Test
    void everyLinkAndEverySourceOfTheWorkbenchResolves() {
        var model = model(DECISION);
        var part = model.listSubjectsWithProperty(RDF.type, Vocabulary.VIEW).next();
        part.listProperties(Vocabulary.EMPTY_TEXT).toList().forEach(text ->
                Turtle.reifiers(text).forEach(reifier -> reifier.addProperty(Vocabulary.WAS_DERIVED_FROM, model.getResource("https://example.org/fixture#D-1"))));
        var comparison = new Comparison(model, FixtureTest.FIXTURE, Workbench.requirements(model, List.of("R-1", "R-2", "R-3", "R-4")));
        var page = Workbench.html(model, acceptance(model, "", comparison), comparison, "");
        assertTrue(page.contains("<h1>Fixture</h1>"), "the name of the model");
        Pattern.compile("href=\"#([^\"]+)\"").matcher(page).results()
                .forEach(m -> assertTrue(page.contains("id=\"" + m.group(1) + "\""), m.group(1)));
        Pattern.compile("data-src=\"([^\"]+)\"").matcher(page).results().flatMap(m -> Arrays.stream(m.group(1).split(" ")))
                .forEach(id -> assertTrue(page.contains("<li data-id=\"" + id + "\">"), id));
        assertTrue(Pattern.compile("<li id=\"n-\\d+\" class=\"sentence\".*?<a class=\"status\" href=\"#a-D-1\"").matcher(page).find(), "the state of the decision");
    }
}

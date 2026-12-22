package org.softwarethatknows.app.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Pattern;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.apache.jena.vocabulary.SKOS;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.FixtureTest;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Vocabulary;

// The comparison, on the fixture of the core: the ids it takes, its sentences and its links.
class ComparisonTest {

    static final Model MODEL = Rdf.read(List.of(FixtureTest.VOCABULARY.toString(), FixtureTest.FIXTURE.resolve("model.ttl").toString()));

    // Each part with its name, its kind and a definition that stands on its own.
    @Test
    void theGlossarySaysWhatEachPartIs() {
        var page = new Comparison(MODEL, FixtureTest.FIXTURE, List.of());
        assertEquals(List.of(), page.missingQuotes());
        assertEquals(List.of(), page.unsourced());
        var html = page.glossaries().replaceAll("</?a[^>]*>", "");
        for (var text : List.of(
                "colspan=\"2\">Entities</th>", "<span id=\"g-Hold\">Hold</span>",
                "A record with one item, one holder and the date and time «Taken». It can also have the date and time «Released».",
                "colspan=\"2\">States</th>", "Open hold</span>",
                "A hold without the date and time «Released».",
                "The «Units» of an item minus the number of open holds of that item.",
                "An action on one item. It makes a hold.",
                "An action on one open hold. It sets the date and time «Released».",
                "The meanings are generated from the knowledge model only"))
            assertTrue(html.contains(text), text);
    }

    @Test
    void aDefinitionLinksToTheDefinitionsOfItsTerms() {
        var glossaries = page(MODEL).glossaries();
        assertTrue(glossaries.contains("An action on one <a href=\"#g-Item\">item</a>. It makes a <a href=\"#g-Hold\">hold</a>."), "links");
        var places = Pattern.compile("id=\"(g-[^\"]+)\"").matcher(glossaries).results().map(m -> m.group(1)).toList();
        Pattern.compile("href=\"#(g-[^\"]+)\"").matcher(glossaries).results().map(m -> m.group(1))
                .forEach(link -> assertTrue(places.contains(link), link));
    }

    @Test
    void aRequirementNamesItself() {
        assertEquals(List.of("R-3", "R-1"), ids(List.of("R-3", "R-1")));
    }

    @Test
    void aUseCaseNamesTheRequirementsOfItsViewAndItsActions() {
        assertEquals(List.of("R-2", "R-3"), ids(List.of("UC-2", "UC-3")));
    }

    @Test
    void aRequirementIsNamedOnce() {
        assertEquals(List.of("R-2"), ids(List.of("R-2", "UC-2")));
    }

    // The fixture names a source for every statement that a sentence is written from.
    @Test
    void everySentenceOfTheFixtureHasASourceOfItsOwn() {
        assertEquals(List.of(), page(MODEL, "R-1", "R-2", "R-3", "R-4").unsourced());
    }

    // Each quote of the fixture is in its document (README.md), after the Markdown is removed.
    @Test
    void everyQuoteOfTheFixtureIsInItsDocument() {
        var page = page(MODEL, "R-1", "R-2", "R-3", "R-4");
        assertEquals(List.of(), page.missingQuotes());
        assertTrue(page.html().contains("data-src=\"s-R-1\""), "the passages are marked");
    }

    @Test
    void aSentenceNamesItsSourcesAndItsStatements() {
        var page = html("R-1");
        assertTrue(page.contains("class=\"sentence\" data-src=\"s-R-1\" data-t=\"t"), "a sentence of the view of items");
        assertTrue(page.contains("<pre class=\"ttl\">ex:Items\n") && page.contains(">a <span class=\"modeling-term\" data-term=\"app:View\">app:View</span></span> ;"), "the view in Turtle");
        assertTrue(page.contains("{| prov:wasDerivedFrom ex:R-1 |}"), "an annotation in Turtle");
    }

    // The modeling glossary has the terms of the model, and not those of the domain.
    @Test
    void theModelingGlossaryExplainsTheTermsOfTheModel() {
        var page = page(MODEL, "R-1").glossaries();
        assertTrue(page.contains("<span data-id=\"app:View\">A page with a list of rows.</span>"), "a term of the vocabulary");
        assertTrue(page.contains("data-id=\"sh:path\""), "a term of SHACL");
        assertTrue(page.contains("Data <span>What is stored, and which values are correct?</span>"), "a category");
        assertFalse(page.contains("data-id=\"ex:"), "a term of the domain");
    }

    @Test
    void aTermHasItsExactRuleIfTheVocabularyHasMoreThanTheMeaning() {
        var page = page(MODEL, "R-1").glossaries();
        assertTrue(page.contains("</span><details class=\"rule\"><summary>Exact rule</summary>"), "a rule below the meaning");
        assertTrue(page.contains("<span data-id=\"app:emptyText\">The text if there are no rows to show.</span></td>"), "a term without a rule");
    }

    // The statement that the term is in, and the sentence that the statement leads to.
    @Test
    void aTermHasAnExampleFromTheModel() {
        var page = page(MODEL, "R-1").glossaries().replaceAll("(<[^>]+>)+", "|");
        List.of("|app:emptyText| &quot;There are no items yet.&quot;@en|If ",
                        "|sh:pattern| &quot;^[A-Z]", " a |app:View|A view that lists ")
                .forEach(text -> assertTrue(page.contains(text), text));
    }

    @Test
    void everyTermOfTheVocabularyHasAnExplanationAndAPlaceInTheGlossary() {
        var vocabulary = Rdf.read(List.of(FixtureTest.VOCABULARY.toString()));
        var placed = vocabulary.listSubjectsWithProperty(RDF.type, SKOS.Collection).toList().stream()
                .flatMap(question -> Rdf.list(question, RDF.value).stream()).toList();
        assertEquals(placed.stream().distinct().toList(), placed, "a term has one place");
        var without = vocabulary.listSubjectsWithProperty(RDF.type).toList().stream()
                .filter(term -> term.isURIResource() && term.getNameSpace().equals(Vocabulary.ACTION.getNameSpace()) && !term.getLocalName().isEmpty())
                .filter(term -> vocabulary.getProperty(term, RDFS.comment, "en") == null || !placed.contains(term))
                .map(Resource::getLocalName).sorted().toList();
        assertEquals(List.of(), without);
    }

    // The text of the sentences of a page, one line each, under the names of the requirements.
    static List<String> text(String page) {
        return Pattern.compile("<h2[^>]*>(.*?)</h2>|<(li|p) id=\"n-[^>]*>(.*?)</\\2>").matcher(page).results()
                .map(m -> (m.group(1) != null ? "## " + m.group(1) : m.group(3)).replaceAll("<[^>]+>", "").strip()).toList();
    }

    static List<String> under(String page, String requirement) {
        var lines = text(page);
        var start = lines.indexOf("## " + requirement) + 1;
        return lines.subList(start, lines.size()).stream().takeWhile(line -> !line.startsWith("## ")).toList();
    }

    static List<String> ids(List<String> ids) {
        return Workbench.requirements(MODEL, ids).stream().map(r -> Rdf.string(r, Vocabulary.ID)).toList();
    }

    static Comparison page(Model model, String... ids) {
        return new Comparison(model, FixtureTest.FIXTURE, Workbench.requirements(model, List.of(ids)));
    }

    static String html(String... ids) {
        return page(MODEL, ids).html();
    }

    // The page in Git does not publish the documents: it has the quoted passages, and links.
    @Test
    void aDocumentThatIsNotThereHasItsPassagesAndALink() {
        var model = copy();
        var fixture = model.listSubjectsWithProperty(RDFS.label, "Requirements of the fixture").next();
        fixture.removeAll(Vocabulary.AT_LOCATION).addProperty(Vocabulary.AT_LOCATION, model.createResource("https://example.org/blob/0a1/requirements.md"));
        var page = page(model, "R-1", "R-2", "R-3").html();
        assertTrue(page.contains("Only the quoted passages. <a href=\"https://example.org/blob/0a1/requirements.md\""), page);
        assertFalse(page.contains("The whole document;"));
    }

    static Model copy() {
        return ModelFactory.createDefaultModel().add(MODEL);
    }

    @Test
    void anActionIsWrittenAsText() {
        assertEquals(List.of(
                "Only a signed-in account with the role «Holder» can do the action «Take».",
                "The action is for one item.",
                "An account with the role «Holder» can do the action for all the items.",
                "There must be a holder whose «Account» is this account. If not, the application gives an error.",
                "The action makes a new hold: its «Item» is the item of the action, its «Holder» is the holder whose «Account» is this account and its «Taken» is the date and the time of the action.",
                "After the change, the application shows the message “You took «Title».”",
                "The «Free» of an item is never less than 0. If the action breaks this rule, it changes nothing, and the application shows the message “No unit of «Title» is free.”",
                "There are never more than 2 holds in the state «Open» with the same «Holder». If the action breaks this rule, it changes nothing, and the application shows the message “You hold two items. Release one first.”"),
                under(html("R-2"), "R-2 Take Item").stream().filter(line -> !line.contains("this kind of part")).limit(8).toList());
    }

    // A rule about something that the entity is linked to.
    @Test
    void aFixedValueAtTheEndOfAPathIsWrittenAsText() {
        var model = copy();
        var rule = model.createResource().addProperty(Vocabulary.WAS_DERIVED_FROM, model.getResource("https://example.org/fixture#R-4"))
                .addProperty(Vocabulary.SH_MESSAGE, "No.")
                .addProperty(Vocabulary.SH_SELECT, "SELECT $this WHERE { $this ex:account/ex:role ?role FILTER (?role != ex:holderRole) }");
        model.add(model.getResource("https://example.org/fixture#HolderShape"), Vocabulary.SH_SPARQL, rule);
        var lines = under(page(model, "R-4").html(), "R-4 Accounts");
        assertTrue(lines.stream().anyMatch(line -> line.startsWith("The «Role» of the «Account» of a holder is always «Holder».")), lines.toString());
    }

    // Release makes a unit free and closes a hold: it can break neither the limit nor the stock.
    @Test
    void anActionNamesOnlyTheRulesThatItCanBreak() {
        var lines = under(html("R-3"), "R-3 Release Item");
        assertTrue(lines.contains("The action sets the «Released» of the hold to the date and the time of the action."), lines.toString());
        assertTrue(lines.contains("A hold is in the state «Open» if it has no «Released»."), lines.toString());
        assertTrue(lines.contains("An account with the role «Holder» can do the action only for the holds for which the account of the holder is this account."), lines.toString());
        assertEquals(List.of(), lines.stream().filter(line -> line.contains("breaks this rule")).toList());
    }

    @Test
    void aCalculatedValueIsWrittenAsText() {
        assertTrue(under(html("R-1"), "R-1 Find Item").stream().anyMatch(line ->
                line.endsWith("«Free» is «Units» minus the number of holds in the state «Open» whose «Item» is this item.")));
    }

    // R-4 is a source of the view of items too: under it stands only what comes from it.
    @Test
    void aViewIsWrittenOnceAndLaterRequirementsLinkToIt() {
        var model = copy();
        model.add(model.getResource("https://example.org/fixture#Items"), Vocabulary.WAS_DERIVED_FROM, model.getResource("https://example.org/fixture#R-4"));
        var page = page(model, "R-1", "R-4").html();
        assertTrue(page.contains("The whole text is under <a href=\"#r-R-1\">R-1 Find Item</a>"), "a link");
        var again = under(page, "R-4 Accounts");
        assertTrue(again.contains("Only a signed-in account with the role «Holder» or «Keeper» can open the view «Items»."), again.toString());
        assertFalse(again.contains("The view sorts the rows by «Title», in alphabetical sequence."), again.toString());
        assertTrue(under(page, "R-1 Find Item").contains("The view sorts the rows by «Title», in alphabetical sequence."));
    }

    @Test
    void theOpenFindingsAreAtTheEnd() {
        assertTrue(html("R-1", "R-2", "R-3").contains("Parts of the knowledge model not yet written as text (<span class=\"open\">orange</span>): 5"), "features and use cases");
        var model = copy();
        var source = model.getResource("https://example.org/fixture#R-1");
        source.removeAll(Vocabulary.VALUE).addProperty(Vocabulary.VALUE, "Not in the document.");
        assertEquals(3, page(model, "R-2").findings(), "the quote, and the feature and the use case of R-2");
        var page = page(model, "R-2").html();
        assertTrue(page.indexOf("Quotes of the knowledge model that are not word for word in their documents: 1") > page.indexOf("id=\"findings\""), "the finding");
    }

    // The annotations of the view name R-1 already; its own list of sources does not repeat it.
    @Test
    void theTurtleOfAPartDoesNotRepeatTheSourcesOfItsStatements() {
        var page = html("R-1");
        var view = page.substring(page.indexOf("<pre class=\"ttl\">ex:Items\n"));
        view = view.substring(0, view.indexOf("</pre>"));
        assertTrue(view.contains("{| prov:wasDerivedFrom ex:R-1"), view);
        assertFalse(view.lines().anyMatch(line -> line.startsWith("  <span") && line.contains("\">prov:wasDerivedFrom ")), view);
    }

    @Test
    void aQuoteIsFoundWithoutItsMarkdownAndItsReferences() {
        var document = "## BR-001\n\n1. The **system** shows the `list` (BR-002).\n2. Use case ends.\n";
        assertTrue(Quotes.found(document, "The system shows the list. Use case ends."));
        assertTrue(Quotes.found(document, "The system shows the list. [...] Use case ends."));
        assertFalse(Quotes.found(document, "The system shows the table."));
    }

    @Test
    void anUnknownIdListsTheIdsThatExist() {
        var error = assertThrows(IllegalArgumentException.class, () -> ids(List.of("X-1")));
        assertTrue(error.getMessage().contains("Requirements: R-1 R-2 R-3 R-4"), error.getMessage());
        assertTrue(error.getMessage().contains("Use cases: UC-1 UC-2 UC-3"), error.getMessage());
    }

    // The values of a hold with one more property: no part of its shape is left out without a word.
    private static String valueOfAHold(String shape) {
        var file = FixtureTest.FIXTURE.resolve("model.ttl");
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, FixtureTest.VOCABULARY.toString());
        try {
            var text = Files.readString(file)
                    .replace("[ sh:path ex:heldAt ; prov:wasDerivedFrom ex:R-3 ] ) ;", "[ sh:path ex:heldAt ] [ sh:path ex:extra ] ) ;")
                    .replace("ex:HoldShape a sh:NodeShape ;", "ex:HoldShape a sh:NodeShape ; sh:property [ sh:path ex:extra ; sh:name \"Extra\"@en ; " + shape + " ] ;");
            model.read(new StringReader(text), file.toUri().toString(), "TTL");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return text(page(model, "R-3").html()).stream()
                .filter(line -> line.contains("hold has") && line.contains("«Extra»")).findFirst().orElse("");
    }

    @Test
    void everyPartOfAPropertyIsWrittenOrMarked() {
        assertEquals("A hold has zero or one «Extra». «Extra» is a text. «Extra» is “a” or “b”.",
                valueOfAHold("sh:datatype xsd:string ; sh:maxCount 1 ; sh:in ( \"a\" \"b\" )"));
        assertEquals("A hold has zero or more values «Extra». «Extra» is an item.", valueOfAHold("sh:class ex:Item"));
        assertEquals("A hold has zero or one «Extra». «Extra» is a number of 0.5 or more.",
                valueOfAHold("sh:datatype xsd:decimal ; sh:maxCount 1 ; sh:minInclusive 0.5"));
        assertEquals("A hold has zero or one «Extra». «Extra» is a date. not yet as text: lessThan of «Extra»",
                valueOfAHold("sh:datatype xsd:date ; sh:maxCount 1 ; sh:lessThan ex:heldAt"));
    }
}

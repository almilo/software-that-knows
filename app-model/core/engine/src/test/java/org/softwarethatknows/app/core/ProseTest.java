package org.softwarethatknows.app.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

// The ids that the page of Prose takes, on the fixture of the core.
class ProseTest {

    static final Prose PROSE = new Prose(FixtureTest.KNOWLEDGE.model(), FixtureTest.FIXTURE);

    @Test
    void aRequirementNamesItself() {
        assertEquals(List.of("R-3", "R-1"), PROSE.requirementIds(List.of("R-3", "R-1")));
    }

    @Test
    void aUseCaseNamesTheRequirementsOfItsViewAndItsActions() {
        assertEquals(List.of("R-2", "R-3"), PROSE.requirementIds(List.of("UC-2", "UC-3")));
    }

    @Test
    void aRequirementIsNamedOnce() {
        assertEquals(List.of("R-2"), PROSE.requirementIds(List.of("R-2", "UC-2")));
    }

    // The fixture names a source for every statement that a sentence is written from.
    @Test
    void everySentenceOfTheFixtureHasASourceOfItsOwn() {
        var prose = new Prose(FixtureTest.KNOWLEDGE.model(), FixtureTest.FIXTURE);
        prose.page(List.of("R-1", "R-2", "R-3", "R-4"));
        assertEquals(List.of(), prose.unsourced);
    }

    // Each quote of the fixture is in its document (README.md), after the Markdown is removed.
    @Test
    void everyQuoteOfTheFixtureIsInItsDocument() {
        var prose = new Prose(FixtureTest.KNOWLEDGE.model(), FixtureTest.FIXTURE);
        var page = prose.page(List.of("R-1", "R-2", "R-3", "R-4"));
        assertEquals(List.of(), prose.missingQuotes);
        assertTrue(page.contains("data-src=\"s-R-1\""), "the passages are marked");
    }

    @Test
    void aSentenceNamesItsSourcesAndItsStatements() {
        var page = new Prose(FixtureTest.KNOWLEDGE.model(), FixtureTest.FIXTURE).page(List.of("R-1"));
        assertTrue(page.contains("class=\"sentence\" data-src=\"s-R-1\" data-t=\"t"), "a sentence of the view of items");
        assertTrue(page.contains("<pre class=\"ttl\">ex:Items\n") && page.contains(">a app:View</span> ;"), "the view in Turtle");
        assertTrue(page.contains("{| prov:wasDerivedFrom ex:R-1 |}"), "an annotation in Turtle");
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
        var error = assertThrows(IllegalArgumentException.class, () -> PROSE.requirementIds(List.of("X-1")));
        assertTrue(error.getMessage().contains("Requirements: R-1 R-2 R-3 R-4"), error.getMessage());
        assertTrue(error.getMessage().contains("Use cases: UC-1 UC-2 UC-3"), error.getMessage());
    }
}

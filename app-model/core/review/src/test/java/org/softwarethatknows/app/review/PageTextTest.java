package org.softwarethatknows.app.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.apache.jena.rdf.model.Model;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.FixtureTest;
import org.softwarethatknows.app.core.Rdf;

// The text of an application without sign-in, with a page for one row and with forms, on the fixture of forms.
class PageTextTest {

    private static final Path FIXTURE = FixtureTest.FIXTURE.resolveSibling("fixture-forms");
    private static final Model MODEL = Rdf.read(List.of(FixtureTest.VOCABULARY.toString(), FIXTURE.resolve("model.ttl").toString()));
    private static final Comparison PAGE = new Comparison(MODEL, FIXTURE,
            Workbench.requirements(MODEL, List.of("R-1", "R-2", "R-3", "R-4", "R-5", "R-6", "R-7")));

    @Test
    void everyPartIsWrittenWithASource() {
        assertEquals(List.of(), PAGE.missingQuotes());
        assertEquals(List.of(), PAGE.unsourced());
        assertEquals(7, PAGE.findings(), "only the features and the use cases, as in the other fixture");
    }

    @Test
    void aSearchIsWrittenAsText() {
        says("R-1 Find Holder",
                "Each person who uses the application can open the view «Holders», without a sign-in. It is for the role «Person».",
                "The user can enter a search text in the field «Beginning of the last name», and starts the search with the button «Find». The view ignores the spaces at the start and at the end of the search text.",
                "When a person clicks a row, the page «Holder» of the holder opens.",
                "If a search finds only one holder, that page opens immediately, without the list.",
                "If there is no holder, the view shows the text “no holder yet” instead of the rows.");
    }

    @Test
    void thePageOfARowIsWrittenAsText() {
        says("R-2 See Holder",
                "For each item, the page shows the checks whose «Item» is this item. For each check, it shows these values, in this sequence: «Date» and «Remark».",
                "If two or more have the same «Date», the page shows them in the sequence in which they were stored.",
                "If there is no such check, it shows the text “never checked”.");
    }

    @Test
    void aFormIsWrittenAsText() {
        says("R-3 Register Holder",
                "The person enters these values, in this sequence: «First name» and «Last name».",
                "The action makes a new holder: its «First name» and «Last name» are the entered values.",
                "Then the application also shows the message “The holder is not registered.”",
                "After the action, the application opens the page «Holder» of the holder.",
                "If the person cancels, nothing changes, and the application opens the view «Holders».");
        says("R-5 Record Check", "The form shows this value of the item: «Item».");
    }

    @Test
    void theRulesOfAnInputAreWrittenAsText() {
        var lines = ComparisonTest.under(PAGE.html(), "R-4 Add Item").toString();
        assertTrue(lines.contains("No two items with the same «Holder» have the same «Title»."), lines);
        assertTrue(lines.contains("is not after the day of the action."), lines);
    }

    // The fixture has no original glossary: every term of the domain is still defined.
    @Test
    void theDomainGlossaryDefinesEveryPart() {
        var page = new Comparison(MODEL, FIXTURE, List.of());
        assertEquals(List.of(), page.unsourced());
        List.of("A record with «Title», the date «Acquired», one kind and one holder.", "A page that shows one holder.", "This text: «First name», a space, «Last name».", "An action on one item. It makes a check.",
                        "An action on one holder. It is for a later release.", "A role of the persons who use the application.")
                .forEach(text -> assertTrue(page.glossaries().replaceAll("</?a[^>]*>", "").contains(text), text));
    }

    private static void says(String requirement, String... sentences) {
        var lines = ComparisonTest.under(PAGE.html(), requirement);
        assertEquals(List.of(), List.of(sentences).stream().filter(sentence -> !lines.contains(sentence)).toList(), String.join("\n", lines));
    }
}

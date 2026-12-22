package org.softwarethatknows.app.springvaadin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.softwarethatknows.app.relational.Unsupported;

// The pages of the fixture without sign-in: a search, the details of a row, and forms.
class FormsFixtureGenerateTest {

    private static final Path FIXTURE = Path.of("../../../core/fixture-forms");
    private static final String JAVA = "src/main/java/org/example/forms/";

    @Test
    void theSameModelGivesTheSameFiles() throws IOException {
        var first = generate("", "");
        for (int run = 0; run < 4; run++) assertEquals(first, generate("", ""), "run " + (run + 2));
    }

    // The tables are those of the project: no migration.
    @Test
    void itWritesThePagesOfTheUseCasesAndWhatTheyRead() throws IOException {
        assertEquals(List.of("check/domain/Check", "check/domain/CheckRepository", "check/ui/CheckForm", "check/ui/RecordCheckView",
                "core/ui/PageParts", "core/ui/RowNotFoundException",
                "holder/domain/Holder", "holder/domain/HolderListItem", "holder/domain/HolderRepository",
                "holder/ui/FindHoldersView", "holder/ui/HolderDetailsView", "holder/ui/HolderForm", "holder/ui/RegisterHolderView",
                "item/domain/Item", "item/domain/ItemRepository", "item/domain/Kind", "item/ui/AddItemView", "item/ui/ItemForm"),
                generate("", "").keySet().stream().filter(file -> !file.contains("/test/")).map(file -> file.replace(JAVA, "").replace(".java", "")).toList());
    }

    @Test
    void anAddressHasTheRowsThatThePageNeeds() throws IOException {
        var files = generate("", "");
        assertTrue(files.get(JAVA + "check/ui/RecordCheckView.java").contains("@Route(value = \"holder/:holderId/item/:itemId/record-a-check\")"));
        assertTrue(files.get(JAVA + "holder/ui/HolderDetailsView.java").contains("\"holder/\" + holder.id() + \"/item/\" + item.id() + \"/record-a-check\""));
    }

    // The database decides when two people store the same value at the same time.
    @Test
    void onlyAFormWithAUniqueValueCanBeRefusedByTheDatabase() throws IOException {
        var files = generate("", "");
        assertTrue(files.get(JAVA + "item/domain/ItemRepository.java").contains("DuplicateKeyException"));
        assertFalse(files.get(JAVA + "check/domain/CheckRepository.java").contains("DuplicateKeyException"));
    }

    @Test
    void everyScenarioIsATest() throws IOException {
        var test = generate("", "").get("src/test/java/org/example/forms/ModelScenariosTest.java");
        var scenarios = Files.readString(FIXTURE.resolve("scenarios.expected.txt")).lines().filter(line -> line.matches("\\w+")).sorted().toList();
        assertEquals(scenarios, test.lines().map(String::strip).filter(line -> line.startsWith("void "))
                .map(line -> line.substring("void ".length(), line.indexOf('('))).sorted().toList());
    }

    @ParameterizedTest
    @CsvSource(delimiterString = "//", textBlock = """
            app:searchText "Find"@en {| prov:wasDerivedFrom ex:R-1 |} ;  //                                           // app:searchText
            app:submitText "Add"@en {| prov:wasDerivedFrom ex:R-4 |} ;   // app:inState ex:open ;                     // app:inState
            ex:holder $this } WHERE { }                                  // ex:holder $this } WHERE { $this ex:x ?x } // without conditions
            ; ex:holder $this } WHERE { }                                // } WHERE { }                               // gives no value
            sh:message "enter a title"@en ;                              //                                           // sh:message
            app:trimmed true ; sh:order 1 ; sh:name "Title"@en ;         // sh:minLength 2 ; sh:order 1 ;             // sh:minLength
            CONCAT(?first, " ", ?last)                                   // UCASE(?last)                              // CONCAT
            app:next ex:HolderDetails {| prov:wasDerivedFrom ex:R-4 |} ; //                                           // app:next
            """)
    void aPartThatIsNotGeneratedStopsTheGenerator(String text, String replacement, String named) {
        var message = assertThrows(Unsupported.class, () -> generate(text, replacement == null ? "" : replacement)).getMessage();
        assertTrue(message.contains(named), message);
    }

    // The generated files after a change of the model.
    private static Map<String, String> generate(String text, String replacement) throws IOException {
        var turtle = Files.readString(FIXTURE.resolve("model.ttl"));
        assertTrue(turtle.contains(text), "the fixture has: " + text);
        var model = FixtureGenerateTest.read(FixtureGenerateTest.VOCABULARY);
        model.read(new StringReader(text.isEmpty() ? turtle : turtle.replace(text, replacement)), FIXTURE.toUri().toString(), "TTL");
        return Generate.files(model, FixtureGenerateTest.read(Path.of("src/test/resources/forms-mapping.ttl")), FixtureGenerateTest.read(FIXTURE.resolve("data.ttl")),
                FixtureGenerateTest.read(FIXTURE.resolve("scenarios.ttl")), List.of("UC-1", "UC-2", "UC-3", "UC-4"));
    }
}

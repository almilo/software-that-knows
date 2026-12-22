package org.softwarethatknows.app.springvaadin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.softwarethatknows.app.relational.Unsupported;

// The generator on changes of the fixture: a part of a model is in the generated code, or it stops the
// generator with a message that names it. It is never left out without a word.
class UnsupportedTest {

    static final Path FIXTURE = FixtureGenerateTest.FIXTURE.resolve("model.ttl");
    static final String SQL = "src/main/resources/db/migration/V002__knowledge_model.sql";
    static final String JAVA = "src/main/java/org/example/fixture/";

    static final String ITEM = "ex:ItemShape a sh:NodeShape ;";

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ex:ItemShape a sh:NodeShape ; | sh:property [ sh:path ex:x ; sh:class ex:Holder ] ;                                   | more than one value
            ex:ItemShape a sh:NodeShape ; | sh:property [ sh:path ex:x ; sh:maxCount 1 ; sh:in ( "a" ) ] ;                        | without sh:datatype
            ex:ItemShape a sh:NodeShape ; | sh:property [ sh:path ex:x ; sh:maxCount 1 ; sh:datatype xsd:date ; sh:lessThan ex:y ] ; | sh:lessThan
            ex:ItemShape a sh:NodeShape ; | sh:property [ sh:path ex:order ; sh:maxCount 1 ; sh:datatype xsd:string ] ;           | map:column
            ex:ItemShape a sh:NodeShape ; | sh:property [ sh:path ex:name ; sh:maxCount 1 ; sh:datatype xsd:string ] ;            | belongs to two entities
            ex:ItemShape a sh:NodeShape ; | sh:closed true ;                                                                     | sh:closed
            ex:TakeItem a app:Action ;    | app:input ( ex:title ) ;                                                             | inputs
            """)
    void aPartThatIsNotGeneratedStopsTheGenerator(String place, String addition, String named) {
        var message = assertThrows(Unsupported.class, () -> generate(place, place + " " + addition)).getMessage();
        assertTrue(message.contains(named), message);
    }

    @Test
    void aViewWithoutATextForNoRowStopsTheGenerator() {
        var message = assertThrows(Unsupported.class,
                () -> generate("app:emptyText \"You hold no items.\"@en {| prov:wasDerivedFrom ex:R-3 |} ;", "")).getMessage();
        assertTrue(message.contains("app:emptyText"), message);
    }

    @Test
    void aListOfValuesIsACheckOfTheTable() {
        var sql = generate(ITEM, ITEM + " sh:property [ sh:path ex:size ; sh:maxCount 1 ; sh:datatype xsd:string ; sh:in ( \"big\" \"small\" ) ] ;").get(SQL);
        assertTrue(sql.contains("CHECK (size IN ('big', 'small'))"), sql);
    }

    // PostgreSQL makes a name without quotes lower case; the Java reads the name as the model has it.
    @Test
    void aVariableOfAMessageKeepsItsCapitals() {
        var service = generate("sh:select \"SELECT ?title WHERE { $this ex:title ?title }\" ;\n                     rdfs:label \"You took {?title}.\"",
                "sh:select \"SELECT ?itemTitle WHERE { $this ex:title ?itemTitle }\" ; rdfs:label \"You took {?itemTitle}.\"")
                .get(JAVA + "hold/domain/TakeItemService.java");
        assertTrue(service.contains("AS \\\"itemTitle\\\" FROM") && service.contains("values.get(\"itemTitle\")"), service);
    }

    @Test
    void theNameOfAFeatureCanHaveSpaces() {
        assertTrue(generate("ex:stock a app:Feature ; rdfs:label \"stock\"", "ex:stock a app:Feature ; rdfs:label \"The stock\"")
                .containsKey(JAVA + "thestock/ui/ItemsView.java"));
    }

    @Test
    void twoColumnsThatEndInTheSamePropertyHaveTwoNames() {
        var row = generate("[ sh:path ex:heldAt ; prov:wasDerivedFrom ex:R-3 ] ) ;",
                "[ sh:path ( ex:holder ex:name ) ] [ sh:path ( ex:lender ex:name ) ] ) ;",
                "ex:HoldShape a sh:NodeShape ;",
                "ex:HoldShape a sh:NodeShape ; sh:property [ sh:path ex:lender ; sh:class ex:Holder ; sh:maxCount 1 ] ;")
                .get(JAVA + "hold/domain/HoldListItem.java");
        assertTrue(row.contains("String holderName, @Nullable String lenderName)"), row);
    }

    // The build of the project takes an unused variable as an error.
    @Test
    void anActionReadsOnlyTheValuesThatItNeeds() {
        var service = generate("app:actor ex:holderRole {| prov:wasDerivedFrom ex:R-3 |} ;\n  app:target", "app:actor ex:keeperRole ;\n  app:target")
                .get(JAVA + "hold/domain/ReleaseHoldService.java");
        assertFalse(service.contains("long account"), service);
        assertTrue(service.contains("LocalDateTime now ="), service);
    }

    // The generated files of the fixture after the changes: each text and its replacement.
    static Map<String, String> generate(String... changes) {
        try {
            var turtle = Files.readString(FIXTURE);
            for (int i = 0; i < changes.length; i += 2) {
                assertTrue(turtle.contains(changes[i]), "the fixture has: " + changes[i]);
                turtle = turtle.replace(changes[i], changes[i + 1]);
            }
            var model = FixtureGenerateTest.read(FixtureGenerateTest.VOCABULARY);
            model.read(new StringReader(turtle), FIXTURE.toUri().toString(), "TTL");
            return FixtureGenerateTest.generate(model);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

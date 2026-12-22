package org.softwarethatknows.app.springvaadin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.jena.rdf.model.Model;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Rdf;

// The generator on the fixture of the core (core/fixture): it needs no domain.
class FixtureGenerateTest {

    // The module runs in stacks/spring-vaadin/generator.
    static final Path VOCABULARY = Path.of("../../../core/vocabulary/app.ttl");
    static final Path FIXTURE = Path.of("../../../core/fixture");

    // The same model gives the same files. Each load gives the blank nodes new ids, and Jena lists
    // statements in an order that depends on them: a generator that follows that order fails here.
    @Test
    void theSameModelGivesTheSameFiles() {
        var first = generate();
        for (int run = 0; run < 4; run++) assertEquals(first, generate(), "run " + (run + 2));
    }

    // The migration holds a table for each entity, not for the account: it is external (the
    // project owns it).
    @Test
    void theMigrationCreatesATableForEachEntity() {
        var tables = generate().get("src/main/resources/db/migration/V002__knowledge_model.sql").lines()
                .filter(line -> line.startsWith("CREATE TABLE "))
                .map(line -> line.substring("CREATE TABLE ".length()))
                .toList();
        assertEquals(List.of("holder", "item", "hold"), tables);
    }

    // Each view and each action of the use cases gets its Java, and each scenario a test method.
    @Test
    void itWritesTheJavaOfEveryViewAndActionAndATestOfEveryScenario() {
        var files = generate();
        for (var file : List.of("stock/ui/ItemsView.java", "stock/domain/ItemsQuery.java",
                "hold/ui/OpenHoldsView.java", "hold/domain/OpenHoldsQuery.java",
                "hold/domain/TakeItemService.java", "hold/domain/ReleaseHoldService.java"))
            assertTrue(files.containsKey("src/main/java/org/example/fixture/" + file), file);
        var test = files.get("src/test/java/org/example/fixture/ModelScenariosTest.java");
        var methods = test.lines().map(String::strip).filter(line -> line.startsWith("void ") && line.contains("_"))
                .map(line -> line.substring("void ".length(), line.indexOf('('))).sorted().toList();
        assertEquals(List.of("account_without_a_holder_record", "hold_limit_reached", "hold_of_another_holder",
                "items_in_the_root_order", "keeper_cannot_take", "no_free_unit", "open_holds_of_the_holder",
                "release_then_take_again", "released_hold", "search_matches_a_part_of_the_code",
                "take_a_free_unit"), methods);
    }

    static Map<String, String> generate() {
        return generate(read(VOCABULARY).add(read(FIXTURE.resolve("model.ttl"))));
    }

    // The files of a model that is the fixture, or a change of it.
    static Map<String, String> generate(Model model) {
        return Generate.files(model, read(Path.of("src/test/resources/fixture-mapping.ttl")), read(FIXTURE.resolve("data.ttl")),
                read(FIXTURE.resolve("scenarios.ttl")), List.of("UC-1", "UC-2", "UC-3"));
    }

    static Model read(Path file) {
        return Rdf.read(List.of(file.toString()));
    }
}

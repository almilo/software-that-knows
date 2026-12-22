package org.softwarethatknows.app.springvaadin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.Relational;

// The generator on the fixture of the core (core/fixture): it needs no domain.
class FixtureGenerateTest {

    // The module runs in stacks/spring-vaadin/generator.
    static final String VOCABULARY = "../../../core/vocabulary/app.ttl";
    static final String FIXTURE = "../../../core/fixture/";
    static final String MAPPING = "src/test/resources/fixture-mapping.ttl";
    static final List<String> USE_CASES = List.of("UC-1", "UC-2", "UC-3");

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
        assertEquals(List.of("item", "holder", "hold"), tables);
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
        // A scenario is a test with its label as @DisplayName.
        var lines = test.lines().map(String::strip).toList();
        var methods = java.util.stream.IntStream.range(1, lines.size())
                .filter(i -> lines.get(i - 1).startsWith("@DisplayName(") && lines.get(i).startsWith("void "))
                .mapToObj(i -> lines.get(i).substring("void ".length(), lines.get(i).indexOf('(')))
                .sorted()
                .toList();
        assertEquals(List.of("account_without_a_holder_record", "hold_limit_reached", "hold_of_another_holder",
                "items_in_the_root_order", "keeper_cannot_take", "no_free_unit", "open_holds_of_the_holder",
                "release_then_take_again", "released_hold", "search_matches_a_part_of_the_code",
                "take_a_free_unit"), methods);
    }

    static Map<String, String> generate() {
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, VOCABULARY);
        RDFDataMgr.read(model, FIXTURE + "model.ttl");
        var mapping = RDFDataMgr.loadModel(MAPPING);
        var files = new LinkedHashMap<>(Generate.files(model, mapping, USE_CASES));
        var knowledge = Knowledge.load(Path.of(VOCABULARY), Path.of(FIXTURE + "model.ttl"));
        var generator = new ScenarioTestGenerator(
                knowledge, new Relational(knowledge.model(), mapping), RDFDataMgr.loadModel(FIXTURE + "data.ttl"));
        var scenarios = Scenarios.load(knowledge, RDFDataMgr.loadModel(FIXTURE + "scenarios.ttl"));
        files.put(generator.path(), generator.content(scenarios, USE_CASES));
        return files;
    }
}

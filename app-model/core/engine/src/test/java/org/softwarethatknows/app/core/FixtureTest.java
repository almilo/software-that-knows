package org.softwarethatknows.app.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.softwarethatknows.app.core.Engine.Status;
import org.softwarethatknows.app.core.Scenarios.Failure;
import org.softwarethatknows.app.core.Scenarios.Kind;
import org.softwarethatknows.app.core.Scenarios.Outcome;
import org.softwarethatknows.app.core.Scenarios.Result;
import org.softwarethatknows.app.core.Scenarios.Rows;

// The engine on the fixture of the core (core/fixture): no domain is needed to test it. Each
// scenario of the fixture has its expected results here, written by hand from the requirements of
// the fixture: the engine must give them. A row holds the values, not their text in a view.
class FixtureTest {

    // The module runs in core/engine.
    static final Path FIXTURE = Path.of("../fixture");
    static final Knowledge KNOWLEDGE =
            Knowledge.load(Path.of("../vocabulary/app.ttl"), FIXTURE.resolve("model.ttl"));
    static final Model DATA = RDFDataMgr.loadModel(FIXTURE.resolve("data.ttl").toString());
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);

    static final Map<String, List<Result>> EXPECTED = Map.ofEntries(
            Map.entry("items_in_the_root_order", List.of(rows(
                    List.of("axe", "AX01", "0"), List.of("Bucket", "BU01", "1"),
                    List.of("Ćart", "CA01", "1"), List.of("drill", "DR01", "3")))),
            Map.entry("search_matches_a_part_of_the_code", List.of(rows(List.of("Bucket", "BU01", "1")))),
            Map.entry("take_a_free_unit", List.of(done("You took drill."), rows(List.of("drill", "DR01", "2")))),
            Map.entry("no_free_unit", List.of(invalid("No unit of axe is free."))),
            Map.entry("hold_limit_reached", List.of(invalid("You hold two items. Release one first."))),
            Map.entry("keeper_cannot_take", List.of(new Failure(Kind.DENIED))),
            Map.entry("account_without_a_holder_record", List.of(new Failure(Kind.PRECONDITION_FAILED))),
            Map.entry("open_holds_of_the_holder", List.of(rows(
                    List.of("Bucket", "2026-11-01T09:00:00"), List.of("axe", "2026-11-02T10:00:00")))),
            Map.entry("release_then_take_again", List.of(done("You released axe."), done("You took axe."))),
            Map.entry("hold_of_another_holder", List.of(new Failure(Kind.NOT_FOUND))),
            Map.entry("released_hold", List.of(new Failure(Kind.NOT_FOUND))));

    static final List<Scenarios.Scenario> SCENARIOS =
            Scenarios.load(KNOWLEDGE, RDFDataMgr.loadModel(FIXTURE.resolve("scenarios.ttl").toString()));

    @Test
    void theDataKeepsEveryInvariant() {
        assertEquals(List.of(), new Engine(KNOWLEDGE, ModelFactory.createDefaultModel().add(DATA)).violations());
    }

    @Test
    void everyScenarioHasAnExpectedResult() {
        assertEquals(EXPECTED.keySet(), SCENARIOS.stream().map(FixtureTest::id).collect(Collectors.toSet()));
    }

    @TestFactory
    List<DynamicTest> theEngineGivesTheExpectedResultOfEveryScenario() {
        return SCENARIOS.stream()
                .map(scenario -> DynamicTest.dynamicTest(id(scenario), () -> assertEquals(
                        EXPECTED.get(id(scenario)), Scenarios.run(KNOWLEDGE, DATA, scenario, NOW))))
                .toList();
    }

    @TestFactory
    List<DynamicTest> theFixturePassesEveryCheckOfAModel() {
        return ModelChecks.ALL.stream()
                .map(check -> DynamicTest.dynamicTest(check.name(),
                        () -> assertEquals(List.of(), ModelChecks.violations(KNOWLEDGE.model(), check))))
                .toList();
    }

    private static String id(Scenarios.Scenario scenario) {
        return scenario.iri().getLocalName();
    }

    @SafeVarargs
    private static Result rows(List<String>... rows) {
        return new Rows(List.of(rows));
    }

    private static Result done(String message) {
        return new Outcome(Status.DONE, List.of(message));
    }

    // An action that would break an invariant changes nothing.
    private static Result invalid(String message) {
        return new Outcome(Status.INVALID, List.of(message));
    }
}

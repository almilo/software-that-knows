package org.softwarethatknows.app.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

// The tests of a domain on the reference engine: the checks of its model, its data, and its scenarios
// with their expected results. A person writes or reviews the expected results
// (scenarios.expected.txt); the engine must give them, and every stack must give what the engine gives.
//
// After a change, the results of the run are in target/scenarios.actual.txt: compare, then copy.
public abstract class DomainTest {

    protected static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);

    protected final Knowledge knowledge;
    protected final Model data;
    private final List<Scenarios.Scenario> scenarios;
    private final Path expected;

    protected DomainTest(Path vocabulary, Path model, Path data, Path scenarios, Path expected) {
        this.knowledge = Knowledge.load(vocabulary, model);
        this.data = Rdf.read(List.of(data.toString()));
        this.scenarios = Scenarios.load(knowledge, Rdf.read(List.of(scenarios.toString())));
        this.expected = expected;
    }

    @TestFactory
    Stream<DynamicTest> theModelPassesEveryCheck() {
        return ModelChecks.ALL.stream().map(check -> DynamicTest.dynamicTest(check.name(),
                () -> assertEquals(List.of(), ModelChecks.violations(knowledge.model(), check))));
    }

    @Test
    void theDataKeepsEveryInvariantAlsoWithThatOfEachScenario() {
        assertEquals(List.of(), new Engine(knowledge, data).violations());
        for (var scenario : scenarios) {
            var all = ModelFactory.createDefaultModel().add(data).add(scenario.given());
            assertEquals(List.of(), new Engine(knowledge, all).violations(), scenario.name());
        }
    }

    @TestFactory
    Stream<DynamicTest> everyScenarioGivesItsExpectedResult() throws IOException {
        var actual = scenarios.stream().map(s -> Scenarios.text(s, Scenarios.run(knowledge, data, s, NOW)).strip()).toList();
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/scenarios.actual.txt"), String.join("\n\n", actual) + "\n");
        var results = byName(actual);
        var expectations = byName(Arrays.asList(Files.readString(expected).strip().split("\n\n")));
        return Stream.concat(expectations.keySet().stream(), results.keySet().stream()).distinct()
                .map(name -> DynamicTest.dynamicTest(name, () -> assertEquals(expectations.get(name), results.get(name))));
    }

    // Each text begins with the name of its scenario, on a line of its own.
    private static Map<String, String> byName(List<String> texts) {
        return texts.stream().collect(Collectors.toMap(text -> text.lines().findFirst().orElse(""), Function.identity()));
    }
}

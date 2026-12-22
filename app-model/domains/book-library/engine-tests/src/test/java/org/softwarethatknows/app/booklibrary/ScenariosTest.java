package org.softwarethatknows.app.booklibrary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Engine;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Scenarios;

// The scenarios of the Book Library (model/scenarios.ttl) on the reference engine:
// they are the source of the generated tests of a stack, so each must run here first.
class ScenariosTest {

    static final Knowledge KNOWLEDGE = BookLibraryModelTest.KNOWLEDGE;
    static final Model DATA = BookLibraryModelTest.load(BookLibraryModelTest.TEST_DATA);
    static final List<Scenarios.Scenario> SCENARIOS = Scenarios.load(KNOWLEDGE, read("../model/scenarios.ttl"));
    static final LocalDateTime NOW = BookLibraryModelTest.NOW;

    @Test
    void everyScenarioGivesOneResultForEachStep() {
        assertEquals(23, SCENARIOS.size());
        assertEquals(List.of(), SCENARIOS.stream()
                .filter(scenario -> Scenarios.run(KNOWLEDGE, DATA, scenario, NOW).size() != scenario.steps().size())
                .map(Scenarios.Scenario::name)
                .toList());
    }

    @Test
    void theGivenDataOfEveryScenarioKeepsEveryInvariant() {
        assertEquals(List.of(), SCENARIOS.stream()
                .filter(scenario -> !new Engine(KNOWLEDGE, ModelFactory.createDefaultModel().add(DATA).add(scenario.given()))
                        .violations().isEmpty())
                .map(Scenarios.Scenario::name)
                .toList());
    }

    // sc:basedOn "UC002BorrowBookTest.<method>" names the test of the same name in the nested class
    // UC002BorrowBook of BookLibraryModelTest, which checks the engine against that test of the tutorial.
    @Test
    void everyTestNamedByAScenarioIsATestOfTheEngine() {
        var tests = Arrays.stream(BookLibraryModelTest.class.getDeclaredClasses())
                .flatMap(nested -> Arrays.stream(nested.getDeclaredMethods()).map(method -> name(nested, method)))
                .toList();
        assertEquals(List.of(), SCENARIOS.stream()
                .flatMap(scenario -> scenario.basedOn().stream())
                .filter(test -> !tests.contains(test))
                .toList());
    }

    private static String name(Class<?> nested, Method method) {
        return nested.getSimpleName() + "Test." + method.getName();
    }

    private static Model read(String file) {
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, file);
        return model;
    }
}

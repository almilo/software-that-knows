package org.softwarethatknows.app.reactbun;

import static java.util.stream.Collectors.partitioningBy;
import static java.util.stream.Collectors.toMap;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.core.Vocabulary;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.ScenarioReader;
import org.softwarethatknows.app.relational.Unsupported;

// The test data and the scenarios (ScenarioReader) as the test of the runtime reads them: the records are the types
// of test/scenarios.ts.
final class TestData {

    // notGenerated: the scenarios with a view or an action that the use cases do not have.
    record All(List<Scenario> generated, List<String> notGenerated) {}

    record Scenario(String name, List<Row> given, List<Step> steps) {}

    record Row(String table, Map<String, Object> values) {}

    record Step(SignIn signIn, Optional<Act> act, Optional<Open> open) {}

    record SignIn(String name, String password) {}

    record Act(String action, long target, String outcome, List<String> messages) {}

    record Open(String view, Optional<String> search, List<List<String>> rows, Optional<String> message) {}

    private final Relational relational;
    private final ScenarioReader reader;

    TestData(Relational relational, ScenarioReader reader) {
        this.relational = relational;
        this.reader = reader;
    }

    All scenarios(List<Scenarios.Scenario> all) {
        var generated = all.stream().collect(partitioningBy(reader::isGenerated));
        return new All(generated.get(true).stream().map(reader::scenario).map(this::scenario).toList(),
                generated.get(false).stream().map(Scenarios.Scenario::name).toList());
    }

    static List<Row> rows(List<ScenarioReader.Row> rows) {
        return rows.stream().map(row -> new Row(row.table(), row.values().stream()
                .collect(toMap(ScenarioReader.Value::column, TestData::value, (first, _) -> first, LinkedHashMap::new)))).toList();
    }

    private Scenario scenario(ScenarioReader.Scenario scenario) {
        return new Scenario(scenario.name(), rows(scenario.given()), scenario.steps().stream().map(this::step).toList());
    }

    private Step step(ScenarioReader.Step step) {
        return new Step(new SignIn(step.username(), password(step)),
                step.act().map(act -> new Act(act.action().getLocalName(), act.target(), act.outcome(), act.messages())),
                step.open().map(open -> new Open(open.view().getLocalName(), open.search(), open.rows(),
                        open.rows().isEmpty() ? Optional.of(open.emptyMessage()) : Optional.empty())));
    }

    // The password of a test account, which its test data has in plain text.
    private String password(ScenarioReader.Step step) {
        return Rdf.statements(step.account()).stream()
                .filter(statement -> relational.model().contains(statement.getPredicate(), RDF.type, Vocabulary.SECRET))
                .map(statement -> statement.getObject().asLiteral().getLexicalForm()).findFirst()
                .orElseThrow(() -> new Unsupported("The test account " + step.account() + " has no password"));
    }

    private static Object value(ScenarioReader.Value value) {
        return switch (value.type()) {
            case "string", "dateTime" -> value.text();
            case "long", "integer", "int" -> Long.valueOf(value.text());
            case "boolean" -> Boolean.valueOf(value.text());
            default -> throw new Unsupported("Given data: a value of type " + value.type());
        };
    }
}

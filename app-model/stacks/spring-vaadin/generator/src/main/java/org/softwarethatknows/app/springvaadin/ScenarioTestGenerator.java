package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.springvaadin.Templates.escape;
import static org.softwarethatknows.app.springvaadin.Templates.lowerFirst;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Resource;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.ScenarioReader;
import org.softwarethatknows.app.relational.Unsupported;

// The test of the scenarios (ScenarioReader) for the stack: it does the steps on the generated services and
// queries. Between scenarios, it puts the stored data back as it was.
final class ScenarioTestGenerator {

    // What the template writes; the arguments of an insert are Java.
    record Test(List<String> tables, List<Bean> beans, List<Method> methods, List<String> notGenerated) {}

    record Bean(String feature, String type, String name) {}

    record Method(String name, String label, List<String> basedOn, List<Insert> given, List<Step> steps) {}

    record Insert(String table, List<Value> values) {}

    record Value(String column, String argument) {}

    record Step(String username, Optional<Act> act, Optional<Open> open) {}

    record Act(String service, String method, long target, String outcome, List<String> messages) {}

    record Open(String query, Optional<String> search, List<Row> rows) {}

    record Row(List<String> values) {}

    private final Relational relational;
    private final ModelReader reader;
    private final ScenarioReader scenarios;
    private final Map<String, Bean> beans = new TreeMap<>();

    ScenarioTestGenerator(Relational relational, ModelReader reader, ScenarioReader scenarios) {
        this.relational = relational;
        this.reader = reader;
        this.scenarios = scenarios;
    }

    // The test, by its path in the project.
    Map<String, String> files(List<Scenarios.Scenario> all) {
        var generated = all.stream().collect(Collectors.partitioningBy(scenarios::isGenerated));
        var methods = generated.get(true).stream().map(scenarios::scenario).map(this::method).toList();
        var test = new Test(relational.tables().stream().map(Table::name).toList(), List.copyOf(beans.values()), methods,
                generated.get(false).stream().map(Scenarios.Scenario::name).toList());
        var base = reader.basePackage();
        return Map.of("src/test/java/" + base.replace('.', '/') + "/ModelScenariosTest.java",
                Templates.render("ModelScenariosTest", test, Map.of("base", base, "now", ScenarioReader.NOW_MARK)));
    }

    private Method method(ScenarioReader.Scenario scenario) {
        return new Method(scenario.name(), scenario.label(), scenario.basedOn(), scenario.given().stream().map(ScenarioTestGenerator::insert).toList(),
                scenario.steps().stream().map(this::step).toList());
    }

    private Step step(ScenarioReader.Step step) {
        return new Step(step.username(),
                step.act().map(act -> new Act(bean(act.action(), act.action().getLocalName() + "Service"),
                        lowerFirst(act.action().getLocalName()), act.target(), act.outcome(), act.messages())),
                step.open().map(open -> new Open(bean(open.view(), reader.name(open.view()) + "Query"), open.search(),
                        open.rows().stream().map(Row::new).toList())));
    }

    // The field of the test for a service or a query.
    private String bean(Resource part, String type) {
        var name = lowerFirst(type);
        beans.put(type, new Bean(reader.feature(part), type, name));
        return name;
    }

    private static Insert insert(ScenarioReader.Row row) {
        return new Insert(row.table(), row.values().stream().map(value -> new Value(value.column(), argument(value))).toList());
    }

    private static String argument(ScenarioReader.Value value) {
        return switch (value.type()) {
            case "string" -> "\"" + escape(value.text()) + "\"";
            case "long" -> value.text() + "L";
            case "integer", "int", "boolean" -> value.text();
            case "dateTime" -> "LocalDateTime.parse(\"" + value.text() + "\")";
            default -> throw new Unsupported("Given data: a value of type " + value.type());
        };
    }
}

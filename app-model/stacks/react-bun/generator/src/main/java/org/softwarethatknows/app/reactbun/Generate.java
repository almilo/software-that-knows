package org.softwarethatknows.app.reactbun;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.jena.rdf.model.Model;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.MigrationGenerator;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.ScenarioReader;
import org.softwarethatknows.app.relational.Slice;

// Generates what the runtime of the stack (stacks/react-bun/runtime) reads: the migration of all entities, the
// views and actions of the use cases named as typed data, the test data, and the scenarios with the results of the
// reference engine.
//   Generate <project> <mapping.ttl> <data.ttl> <scenarios.ttl> <use case id>... -- <model.ttl>...
public final class Generate {

    private Generate() {}

    public static void main(String[] args) throws IOException {
        var all = List.of(args);
        var split = all.indexOf("--");
        var files = files(Rdf.read(all.subList(split + 1, all.size())), Rdf.read(all.subList(1, 2)), Rdf.read(all.subList(2, 3)),
                Rdf.read(all.subList(3, 4)), all.subList(4, split));
        for (var file : files.entrySet()) {
            var path = Path.of(args[0], file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue());
            System.out.println("Generated " + path);
        }
    }

    // The generated files, by their path in the project.
    public static Map<String, String> files(Model model, Model mapping, Model data, Model scenarios, List<String> useCases) {
        var relational = new Relational(model, mapping);
        var slice = Slice.of(model, useCases);
        var knowledge = new Knowledge(model);
        var reader = new ScenarioReader(knowledge, relational, slice, data);
        var files = new TreeMap<String, String>();
        files.put("src/generated/migration.sql", new MigrationGenerator(relational).completeMigration());
        files.put("src/generated/application.ts", typed("Application", "../application", "application",
                new ApplicationData(knowledge, relational).application(slice)));
        files.put("src/generated/test-data.ts", typed("TableRow[]", "../server/database", "testData", TestData.rows(reader.rows(data))));
        files.put("src/generated/scenarios.ts", typed("Scenarios", "../../test/scenarios", "scenarios",
                new TestData(relational, reader).scenarios(Scenarios.load(knowledge, scenarios))));
        return files;
    }

    // A file with one constant of a type of the runtime.
    private static String typed(String type, String from, String name, Object value) {
        return """
                // Generated from the knowledge model. Do not change it here: change the model, and generate again.
                import type { %s } from "%s";

                export const %s: %s = %s;
                """.formatted(type.replace("[]", ""), from, name, type, Json.text(value));
    }
}

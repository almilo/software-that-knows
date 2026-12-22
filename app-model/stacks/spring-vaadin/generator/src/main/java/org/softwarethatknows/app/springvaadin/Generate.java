package org.softwarethatknows.app.springvaadin;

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

// Generates the code of the stack from a knowledge model into a project: the migration of all entities,
// the Java of the views and actions of the use cases named, and the test of their scenarios.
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
        var reader = new ModelReader(relational);
        var slice = Slice.of(model, useCases);
        var knowledge = new Knowledge(model);
        var files = new TreeMap<String, String>();
        // An application without sign-in has pages; its tables are those of the project.
        if (knowledge.accountClass().isEmpty()) {
            var pages = new PageReader(relational, reader);
            files.putAll(PageGenerator.files(pages, slice));
            files.putAll(new PageTestGenerator(knowledge, pages, slice, data).files(Scenarios.load(knowledge, scenarios)));
            return files;
        }
        files.put("src/main/resources/db/migration/V002__knowledge_model.sql", new MigrationGenerator(relational).migration());
        files.putAll(JavaGenerator.files(reader, slice));
        files.putAll(new ScenarioTestGenerator(relational, reader, new ScenarioReader(knowledge, relational, slice, data)).files(Scenarios.load(knowledge, scenarios)));
        return files;
    }
}

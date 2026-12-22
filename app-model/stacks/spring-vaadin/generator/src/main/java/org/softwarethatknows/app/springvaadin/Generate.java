package org.softwarethatknows.app.springvaadin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.MigrationGenerator;

// Generates the code of the tutorial's stack from the knowledge model into a project:
//   Generate <project> <mapping.ttl> <use case id>... -- <model.ttl>...
// The migration of all entities, and the Java of the views of the use cases named.
public final class Generate {

    public static final String MIGRATION = "src/main/resources/db/migration/V002__knowledge_model.sql";

    public static void main(String[] args) throws IOException {
        var all = List.of(args);
        var split = all.indexOf("--");
        var project = Path.of(args[0]);
        var mapping = ModelFactory.createDefaultModel();
        RDFDataMgr.read(mapping, args[1]);
        var useCases = all.subList(2, split);
        var model = ModelFactory.createDefaultModel();
        for (var file : all.subList(split + 1, all.size())) RDFDataMgr.read(model, file);

        for (var file : files(model, mapping, useCases).entrySet()) {
            var path = project.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue());
            System.out.println("Generated " + path);
        }
    }

    // The generated files, by their path in the project.
    public static Map<String, String> files(Model model, Model mapping, List<String> useCases) {
        var relational = new Relational(model, mapping);
        var aliases = aliases(relational);
        var files = new LinkedHashMap<String, String>();
        files.put(MIGRATION, renumber(new MigrationGenerator(relational).migration(), aliases));
        for (var file : new JavaGenerator(relational).files(useCases).entrySet())
            files.put("src/main/java/" + file.getKey(), renumber(file.getValue(), aliases));
        return files;
    }

    // The SQL aliases of the translator (<table>_<n>) count up over the whole run, so their numbers
    // depend on the order in which Jena lists the statements of the model, and that order is not
    // fixed. In each file they are numbered again from 1, in the order they appear: the same model
    // gives the same files.
    static Pattern aliases(Relational relational) {
        var names = relational.tables().stream()
                .flatMap(t -> Stream.of(t.name(), MigrationGenerator.derivedName(t)))
                .distinct().sorted(Comparator.comparing(String::length).reversed()).map(Pattern::quote)
                .collect(Collectors.joining("|"));
        return Pattern.compile("\\b(" + names + ")_(\\d+)\\b");
    }

    static String renumber(String content, Pattern aliases) {
        var numbers = new HashMap<String, Integer>();
        return aliases.matcher(content).replaceAll(m -> m.group(1) + "_"
                + numbers.computeIfAbsent(m.group(), _ -> numbers.size() + 1));
    }

}

package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.core.Vocabulary.DETAILS;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.relational.Slice;

// The Java of the pages of some use cases, for an application without sign-in, package by feature:
//   <base>.core.ui           what the pages share: PageParts, RowNotFoundException
//   <base>.<feature>.domain  for an entity its record and <Entity>Repository; for a search its row type
//   <base>.<feature>.ui      <View>View, <Action>View and <Entity>Form
// The tables are those of the project: this generator writes no migration.
final class PageGenerator {

    private final PageReader reader;
    private final Map<String, String> files = new LinkedHashMap<>();

    private PageGenerator(PageReader reader) {
        this.reader = reader;
    }

    // The files, by their path in the project. The records and the repositories have what the pages read: they are last.
    static Map<String, String> files(PageReader reader, Slice slice) {
        var generator = new PageGenerator(reader);
        generator.write("core.ui", "PageParts", "PageParts", Map.of());
        generator.write("core.ui", "RowNotFoundException", "PageNotFound", Map.of());
        slice.views().stream().filter(view -> !view.hasProperty(RDF.type, DETAILS)).map(reader::search)
                .forEach(search -> generator.write(search.feature() + ".ui", search.name() + "View", "PageSearch", search));
        slice.views().stream().filter(view -> view.hasProperty(RDF.type, DETAILS)).map(reader::details)
                .forEach(details -> generator.write(details.feature() + ".ui", details.name() + "View", "PageDetails", details));
        slice.actions().stream().map(reader::form).forEach(generator::form);
        reader.records().forEach(record -> generator.write(record.feature() + ".domain", record.name(), "PageRecord", record));
        reader.rows().forEach(row -> generator.write(row.feature() + ".domain", row.name(), "PageRow", row));
        reader.repositories().forEach(repository -> generator.write(repository.entity.feature() + ".domain",
                repository.entity.name() + "Repository", "PageRepository", repository));
        return generator.files;
    }

    private void form(PageReader.FormPage page) {
        var form = page.form();
        write(form.feature() + ".ui", form.name(), "PageForm", form);
        write(page.feature() + ".ui", page.name() + "View", "PageFormView", page);
    }

    private void write(String subpackage, String type, String template, Object values) {
        var path = "src/main/java/" + (reader.basePackage() + "." + subpackage).replace('.', '/') + "/" + type + ".java";
        if (files.put(path, withoutUnusedImports(Templates.render(template, values, reader.common()))) != null) throw new IllegalStateException("Two files " + path);
    }

    // A template imports all that it can use; a file has the imports whose name it reads.
    private static String withoutUnusedImports(String java) {
        var body = java.replaceAll("(?m)^import .*\\R", "");
        return java.lines().filter(line -> !line.startsWith("import ")
                || Pattern.compile("(?<![.\\w])" + line.replaceAll(".*\\.(\\w+);", "$1") + "\\b").matcher(body).find())
                .collect(Collectors.joining("\n", "", "\n")).replaceAll("\n{3,}", "\n\n");
    }
}

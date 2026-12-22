package org.softwarethatknows.app.springvaadin;

import java.util.LinkedHashMap;
import java.util.Map;
import org.softwarethatknows.app.relational.Slice;

// The Java of the actions and the views of some use cases, package by feature:
//   <base>.core.model        what every action uses: its exceptions, its transaction, the invariants
//   <base>.<feature>.domain  for an action <Action>Service; for a view its row type, <View>Repository and <View>Query
//   <base>.<feature>.ui      <View>View, with the route, the grid "<feature>-grid" and the field "<feature>-search"
final class JavaGenerator {

    private final ModelReader reader;
    private final String base;
    private final Map<String, String> files = new LinkedHashMap<>();

    private JavaGenerator(ModelReader reader) {
        this.reader = reader;
        this.base = reader.basePackage();
    }

    // The files, by their path in the project.
    static Map<String, String> files(ModelReader reader, Slice slice) {
        var generator = new JavaGenerator(reader);
        if (!slice.actions().isEmpty()) generator.core();
        slice.actions().forEach(action -> generator.action(reader.action(action)));
        slice.views().forEach(view -> generator.view(reader.view(view, slice)));
        return generator.files;
    }

    private void core() {
        exception("ActionRefusedException", "The action would break an invariant: its message says which. Nothing is changed.");
        exception("NotFoundException", "The target does not exist for the account: not readable by it, or not in the state of the action.");
        exception("PreconditionFailedException", "A precondition of the action is false: an error, not a flow.");
        write("core.model", "Transactions", "Transactions", Map.of());
        write("core.model", "Invariants", "Invariants", Map.of("invariants", reader.invariants()));
    }

    private void exception(String name, String meaning) {
        write("core.model", name, "Exception", Map.of("name", name, "meaning", meaning));
    }

    private void action(ModelReader.Action action) {
        write(action.feature() + ".domain", action.name() + "Service", "Service", action);
    }

    private void view(ModelReader.View view) {
        write(view.feature() + ".domain", view.row(), "Row", view);
        write(view.feature() + ".domain", view.name() + "Repository", "Repository", view);
        write(view.feature() + ".domain", view.name() + "Query", "Query", view);
        write(view.feature() + ".ui", view.name() + "View", "View", view);
    }

    private void write(String subpackage, String type, String template, Object values) {
        var name = base + "." + subpackage;
        var folder = "src/main/java/" + name.replace('.', '/') + "/";
        files.put(folder + "package-info.java", Templates.render("PackageInfo", Map.of("package", name), Map.of()));
        files.put(folder + type + ".java", Templates.render(template, values, Map.of("base", base)));
    }
}

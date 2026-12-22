package org.softwarethatknows.app.relational;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.ResourceFactory;
import org.softwarethatknows.app.core.Vocabulary;
import org.softwarethatknows.app.relational.Relational.Column;
import org.softwarethatknows.app.relational.Relational.Table;

// The Flyway migration of the entities: tables, keys, references, the constraints of the property
// shapes, the invariants that read one row (CHECK), the collations of the model, and one SQL view for
// each entity with derived values. An invariant that reads other rows is named in a comment: it is
// not generated yet.
public final class MigrationGenerator {

    static final Property SH_SPARQL = ResourceFactory.createProperty(Vocabulary.SH, "sparql");
    public static final Property SH_MESSAGE = ResourceFactory.createProperty(Vocabulary.SH, "message");
    public static final Property SH_SELECT = ResourceFactory.createProperty(Vocabulary.SH, "select");

    // The names of the collations that the generated code orders texts by.
    public static final String ORDERING = "app_ordering";
    public static final String ORDERING_IGNORE_CASE = "app_ordering_ignore_case";

    private final Relational relational;
    private final SqlTranslator translator;

    public MigrationGenerator(Relational relational) {
        this.relational = relational;
        this.translator = new SqlTranslator(relational);
    }

    public String migration() {
        var sql = new StringBuilder("""
                -- Generated from the knowledge model by MigrationGenerator. Do not change it here: change the
                -- model, and generate again.

                """);
        if (relational.model().listSubjectsWithProperty(Vocabulary.COLLATION, Vocabulary.UNICODE_ROOT).hasNext()) {
            sql.append("-- app:unicodeRoot: the Unicode root collation; without case for app:ignoreCase.\n")
                    .append("CREATE COLLATION ").append(ORDERING).append(" (provider = icu, locale = 'und');\n")
                    .append("CREATE COLLATION ").append(ORDERING_IGNORE_CASE)
                    .append(" (provider = icu, locale = 'und-u-ks-level2', deterministic = false);\n\n");
        }
        for (var table : ordered()) sql.append(table(table));
        for (var table : ordered()) if (!table.derived().isEmpty()) sql.append(derivedView(table));
        return sql.toString();
    }

    // Tables after the tables they reference.
    List<Table> ordered() {
        var done = new LinkedHashSet<Table>();
        var pending = new ArrayList<>(relational.tables().stream().filter(t -> !t.external()).toList());
        while (!pending.isEmpty()) {
            var next = pending.stream()
                    .filter(t -> t.columns().stream().filter(Column::reference)
                            .map(c -> relational.table(c.target().orElseThrow()))
                            .allMatch(r -> r.external() || done.contains(r) || r.equals(t)))
                    .findFirst().orElseThrow(() -> new Relational.Unsupported("References in a circle"));
            done.add(next);
            pending.remove(next);
        }
        return List.copyOf(done);
    }

    String table(Table table) {
        var name = table.name();
        var lines = new ArrayList<String>();
        lines.add(pad("id", 12) + pad("BIGINT", 13) + "DEFAULT nextval('" + table.sequence() + "') PRIMARY KEY");
        var constraints = new ArrayList<String>();
        for (var column : table.columns()) {
            lines.add((pad(column.name(), 12) + pad(type(column), 13) + (column.required() ? "NOT NULL" : "")).stripTrailing());
            if (column.reference())
                constraints.add("CONSTRAINT " + name + "_" + column.name() + "_fk FOREIGN KEY (" + column.name()
                        + ") REFERENCES " + relational.table(column.target().orElseThrow()).name() + " (id)");
            if (column.unique()) constraints.add("CONSTRAINT " + name + "_" + column.name() + "_uk UNIQUE (" + column.name() + ")");
            var checks = new ArrayList<String>();
            column.minLength().filter(n -> n > 0).ifPresent(n -> checks.add("char_length(" + column.name() + ") >= " + n));
            column.pattern().ifPresent(p -> checks.add(column.name() + " ~ '" + p.replace("'", "''") + "'"));
            if (column.minimum().isPresent() && column.maximum().isPresent())
                checks.add(column.name() + " BETWEEN " + column.minimum().get() + " AND " + column.maximum().get());
            else {
                column.minimum().ifPresent(m -> checks.add(column.name() + " >= " + m));
                column.maximum().ifPresent(m -> checks.add(column.name() + " <= " + m));
            }
            if (!checks.isEmpty())
                constraints.add("CONSTRAINT " + name + "_" + column.name() + "_ck CHECK (" + String.join(" AND ", checks) + ")");
        }
        var checkedByActions = new ArrayList<String>();
        var invariant = 0;
        for (var constraint : relational.constraints(table)) {
            var message = constraint.getProperty(SH_MESSAGE).getString();
            var violation = translator.rowViolation(constraint.getProperty(SH_SELECT).getString(), table);
            if (violation == null) {
                checkedByActions.add("-- The invariant \"" + message + "\" reads other rows: the actions check it (Invariants).");
            } else {
                constraints.add("-- " + message + "\n    CONSTRAINT " + name + "_invariant_" + (++invariant)
                        + "_ck CHECK (NOT (" + violation + "))");
            }
        }
        lines.addAll(constraints);
        return "CREATE SEQUENCE " + table.sequence() + " START WITH " + relational.sequenceStart() + " INCREMENT BY 1;\n\n"
                + "CREATE TABLE " + name + "\n(\n    " + String.join(",\n    ", lines) + "\n);\n"
                + (checkedByActions.isEmpty() ? "" : String.join("\n", checkedByActions) + "\n") + "\n";
    }

    // One view with the columns of the table and its derived values: what a query reads.
    String derivedView(Table table) {
        var name = table.name();
        var focus = new SqlTranslator.Row(name, table);
        var columns = new ArrayList<String>();
        columns.add(name + ".*");
        for (var derived : table.derived())
            columns.add("CAST(" + translator.derived(derived.construct(), focus) + " AS " + sqlType(derived.datatype(), java.util.Optional.empty())
                    + ") AS " + derived.name());
        return "-- " + name + " with its derived values.\nCREATE VIEW " + derivedName(table) + " AS\nSELECT "
                + String.join(",\n       ", columns) + "\nFROM " + name + ";\n\n";
    }

    public static String derivedName(Table table) {
        return table.name() + "_derived";
    }

    static String type(Column column) {
        if (column.reference()) return "BIGINT";
        if (column.datatype().isEmpty()) throw new Relational.Unsupported("A column without a datatype: " + column.property());
        return sqlType(column.datatype().get(), column.maxLength());
    }

    static String sqlType(String datatype, java.util.Optional<Integer> maxLength) {
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> maxLength.map(n -> "VARCHAR(" + n + ")").orElse("TEXT");
            case "integer", "int" -> "INTEGER";
            case "long" -> "BIGINT";
            case "decimal" -> "NUMERIC";
            case "boolean" -> "BOOLEAN";
            case "date" -> "DATE";
            case "dateTime" -> "TIMESTAMP";
            default -> throw new Relational.Unsupported("A datatype without an SQL type: " + datatype);
        };
    }

    static String pad(String text, int width) {
        return String.format("%-" + width + "s", text) + " ";
    }
}

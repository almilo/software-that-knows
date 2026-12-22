package org.softwarethatknows.app.relational;

import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.relational.Relational.Column;
import org.softwarethatknows.app.relational.Relational.Table;

// The Flyway migration of the entities: tables, keys, references, the constraints of the property
// shapes, the invariants that read one row (CHECK), the collations of the model, and one SQL view for
// each entity with derived values. An invariant that reads other rows is named in a comment: the
// stack checks it in its actions.
public final class MigrationGenerator {

    // The names of the collations that the generated code orders texts by.
    public static final String ORDERING = "app_ordering";
    public static final String ORDERING_IGNORE_CASE = "app_ordering_ignore_case";

    // The same order as the first one, with the name that PostgreSQL has for it: for a database that has no migration of ours.
    public static final String UNICODE_ROOT_COLLATION = "und-x-icu";

    private final Relational relational;
    private final SqlTranslator translator;

    public MigrationGenerator(Relational relational) {
        this.relational = relational;
        this.translator = new SqlTranslator(relational);
    }

    // The migration for a project that has the tables of the external entities already.
    public String migration() {
        return migration(relational.tables().stream().filter(table -> !table.external()).toList());
    }

    // The migration for a project that has no table yet: the external entities get their tables too.
    public String completeMigration() {
        return migration(relational.tables());
    }

    private String migration(List<Table> tables) {
        values(relational.model(), SH_PROPERTY).flatMap(shape -> statements(shape.asResource()).stream())
                .filter(statement -> Relational.FORM_TERMS.contains(statement.getPredicate())).findFirst().ifPresent(rule -> {
                    throw new Unsupported("Not generated yet in a migration: app:" + rule.getPredicate().getLocalName());
                });
        var sql = new StringBuilder("""
                -- Generated from the knowledge model by MigrationGenerator. Do not change it here: change the
                -- model, and generate again.

                """);
        if (relational.model().contains(null, COLLATION, UNICODE_ROOT))
            sql.append("""
                    -- app:unicodeRoot: the Unicode root collation; without case for app:ignoreCase.
                    CREATE COLLATION %s (provider = icu, locale = 'und');
                    CREATE COLLATION %s (provider = icu, locale = 'und-u-ks-level2', deterministic = false);

                    """.formatted(ORDERING, ORDERING_IGNORE_CASE));
        tables.forEach(table -> sql.append(table(table)));
        tables.stream().filter(table -> !table.derived().isEmpty()).forEach(table -> sql.append(derivedView(table)));
        return sql.toString();
    }

    private String table(Table table) {
        var lines = new ArrayList<String>();
        lines.add("%-12s %-13s ".formatted("id", "BIGINT") + "DEFAULT nextval('" + table.sequence() + "') PRIMARY KEY");
        for (var column : table.columns())
            lines.add("%-12s %-13s %s".formatted(column.name(), type(column), column.required() ? "NOT NULL" : "").stripTrailing());
        for (var column : table.columns()) lines.addAll(constraints(table, column));
        var elsewhere = new StringBuilder();
        var invariants = 0;
        for (var constraint : relational.constraints(table)) {
            var message = string(constraint, SH_MESSAGE);
            var violation = translator.rowViolation(string(constraint, SH_SELECT), table);
            if (violation.isEmpty())
                elsewhere.append("-- The invariant \"").append(message).append("\" reads other rows: the actions check it (Invariants).\n");
            else
                lines.add("-- " + message + "\n    CONSTRAINT " + table.name() + "_invariant_" + ++invariants
                        + "_ck CHECK (NOT (" + violation.get() + "))");
        }
        return "CREATE SEQUENCE " + table.sequence() + " START WITH " + relational.sequenceStart() + " INCREMENT BY 1;\n\n"
                + "CREATE TABLE " + table.name() + "\n(\n    " + String.join(",\n    ", lines) + "\n);\n" + elsewhere + "\n";
    }

    private List<String> constraints(Table table, Column column) {
        var constraint = "CONSTRAINT " + table.name() + "_" + column.name();
        var constraints = new ArrayList<String>();
        if (column.reference())
            constraints.add(constraint + "_fk FOREIGN KEY (" + column.name() + ") REFERENCES "
                    + relational.table(column.target().orElseThrow()).name() + " (id)");
        if (column.unique()) constraints.add(constraint + "_uk UNIQUE (" + column.name() + ")");
        var checks = checks(column);
        if (!checks.isEmpty()) constraints.add(constraint + "_ck CHECK (" + String.join(" AND ", checks) + ")");
        return constraints;
    }

    private List<String> checks(Column column) {
        var name = column.name();
        var checks = new ArrayList<String>();
        column.minLength().filter(n -> n > 0).ifPresent(n -> checks.add("char_length(" + name + ") >= " + n));
        column.pattern().ifPresent(pattern -> checks.add(name + " ~ " + SqlTranslator.quoted(pattern)));
        if (column.roles()) checks.add(name + " IN (" + codes() + ")");
        if (!column.values().isEmpty()) checks.add(name + " IN (" + String.join(", ", column.values()) + ")");
        column.minimum().ifPresent(minimum -> checks.add(name + " >= " + minimum));
        column.maximum().ifPresent(maximum -> checks.add(name + " <= " + maximum));
        return checks;
    }

    // The codes of the roles as SQL literals.
    private String codes() {
        return subjects(relational.model(), RDF.type, ROLE_CLASS).map(role -> SqlTranslator.quoted(string(role, CODE))).sorted().collect(Collectors.joining(", "));
    }

    // One view with the columns of the table and its derived values: what a query reads.
    private String derivedView(Table table) {
        var focus = new SqlTranslator.Row(table.name(), table);
        var columns = Stream.concat(Stream.of(table.name() + ".*"), table.derived().stream()
                .map(derived -> "CAST(" + translator.derived(derived.construct(), focus) + " AS " + type(derived.datatype()) + ") AS " + derived.name()));
        return "-- " + table.name() + " with its derived values.\nCREATE VIEW " + table.source() + " AS\nSELECT "
                + columns.collect(Collectors.joining(",\n       ")) + "\nFROM " + table.name() + ";\n\n";
    }

    private static String type(Column column) {
        if (column.reference()) return "BIGINT";
        if (column.roles()) return "TEXT";
        var type = type(column.datatype().orElseThrow(() -> new Unsupported("A column without a datatype: " + column.property())));
        return type.equals("TEXT") ? column.maxLength().map(n -> "VARCHAR(" + n + ")").orElse(type) : type;
    }

    private static String type(String datatype) {
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> "TEXT";
            case "integer", "int" -> "INTEGER";
            case "long" -> "BIGINT";
            case "decimal" -> "NUMERIC";
            case "boolean" -> "BOOLEAN";
            case "date" -> "DATE";
            case "dateTime" -> "TIMESTAMP";
            default -> throw new Unsupported("A datatype without an SQL type: " + datatype);
        };
    }
}

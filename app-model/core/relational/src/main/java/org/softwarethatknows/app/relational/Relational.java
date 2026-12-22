package org.softwarethatknows.app.relational;

import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.XSD;

// The model as tables and columns, by the conventions of the generator and the few exceptions of a
// mapping file (map: vocabulary):
//   table     snake case of the entity's local name, or map:table
//   column    snake case of the property's local name, "_id" after it for a reference, or map:column
//   key       "id", BIGINT from the sequence <table>_seq, which starts at map:sequenceStart
// An external entity (app:External) is a table that exists already: it is referenced, not created.
// A part of a shape that has no place in a table stops the generator (Unsupported): it is never left out
// without a word.
public final class Relational {

    private static final String MAP = "https://example.org/map#";
    private static final Property MAP_TABLE = term("table");
    private static final Property MAP_COLUMN = term("column");
    private static final Property SEQUENCE_START = term("sequenceStart");

    // The rules of a field that only a form keeps: the migration does not write them, and stops at them.
    static final Set<Property> FORM_TERMS = Set.of(TRIMMED, NOT_AFTER, UNIQUE_WITHIN, IGNORE_CASE, SH_DEFAULT_VALUE);

    // The terms of app: and sh: that the generators read from a shape. Another one stops them.
    private static final Set<Property> NODE_SHAPE = Set.of(SH_TARGET_CLASS, SH_PROPERTY, SH_SPARQL, SH_RULE, READABLE_BY);
    private static final Set<Property> PROPERTY_SHAPE = Set.of(SH_PATH, SH_DATATYPE, SH_CLASS, SH_MIN_COUNT, SH_MAX_COUNT,
            SH_MIN_LENGTH, SH_MAX_LENGTH, SH_PATTERN, SH_MIN_INCLUSIVE, SH_MAX_INCLUSIVE, SH_IN, UNIQUE, SH_ORDER, SH_NAME,
            SH_DESCRIPTION, SH_MESSAGE, TRIMMED, NOT_AFTER, UNIQUE_WITHIN, IGNORE_CASE, SH_DEFAULT_VALUE);

    // The words that PostgreSQL does not take as the name of a table or a column (pg_get_keywords).
    private static final Set<String> RESERVED = Set.of("""
            all analyse analyze and any array as asc asymmetric authorization binary both case cast check
            collate collation column concurrently constraint create cross current_date
            current_role current_schema current_time current_timestamp current_user default deferrable desc
            distinct do else end except false fetch for foreign freeze from full grant group having ilike in
            initially inner intersect into is isnull join lateral leading left like limit localtime
            localtimestamp natural not notnull null offset on only or order outer overlaps placing primary
            references returning right select session_user similar some symmetric system_user table
            tablesample then to trailing true union unique user using variadic verbose when where window
            with
            """.strip().split("\\s+"));

    public record Column(
            Property property,
            String name,
            Optional<String> datatype,
            Optional<Resource> target,
            boolean required,
            Optional<Integer> minLength,
            Optional<Integer> maxLength,
            Optional<String> pattern,
            Optional<String> minimum,
            Optional<String> maximum,
            List<String> values,
            boolean unique,
            boolean roles,
            int order) {

        public boolean reference() {
            return target.isPresent() && !roles;
        }
    }

    public record Derived(Property property, String name, String datatype, String construct) {}

    public record Table(Resource entity, String name, boolean external, List<Column> columns, List<Derived> derived) {

        public Optional<Column> column(Property property) {
            return columns.stream().filter(c -> c.property().equals(property)).findFirst();
        }

        public Optional<Derived> derived(Property property) {
            return derived.stream().filter(d -> d.property().equals(property)).findFirst();
        }

        // What a query reads: the table, or its view with the derived values.
        public String source() {
            return derived.isEmpty() ? name : name + "_derived";
        }

        public String sequence() {
            return name + "_seq";
        }
    }

    private final Model model;
    private final Model mapping;
    private final Map<Resource, Table> tables = new LinkedHashMap<>();

    public Relational(Model model, Model mapping) {
        this.model = model;
        this.mapping = mapping;
        var read = Stream.of(EXTERNAL, ENTITY).flatMap(kind -> subjects(model, RDF.type, kind))
                .sorted(Comparator.comparing(Resource::getURI)).map(this::read).toList();
        ordered(read).forEach(table -> tables.put(table.entity(), table));
        // A query names a property without its entity, so a property is a column of one table only.
        var entities = new HashMap<Property, Resource>();
        for (var table : tables())
            for (var column : table.columns()) {
                var other = entities.put(column.property(), table.entity());
                if (other != null)
                    throw new Unsupported("The property " + column.property() + " belongs to two entities, " + other + " and "
                            + table.entity() + "; give each its own property");
            }
    }

    public Model model() {
        return model;
    }

    // Each table after the tables that it refers to.
    public List<Table> tables() {
        return List.copyOf(tables.values());
    }

    public Table table(Resource entity) {
        var table = tables.get(entity);
        if (table == null) throw new Unsupported("Not an entity: " + entity);
        return table;
    }

    // The table whose column is the property; a derived property counts as a column of its table.
    public Table tableOf(Property property) {
        return tables.values().stream()
                .filter(t -> t.column(property).isPresent() || t.derived(property).isPresent())
                .findFirst().orElseThrow(() -> new Unsupported("No column for " + property));
    }

    // The SHACL-SPARQL constraints of the shapes of an entity, by message, then by query.
    public List<Resource> constraints(Table table) {
        return subjects(model, SH_TARGET_CLASS, table.entity())
                .flatMap(shape -> resources(shape, SH_SPARQL).stream())
                .sorted(Comparator.comparing((Resource c) -> string(c, SH_MESSAGE)).thenComparing(c -> string(c, SH_SELECT)))
                .toList();
    }

    public int sequenceStart() {
        return setting(SEQUENCE_START).map(value -> value.asLiteral().getInt()).orElse(1);
    }

    // A term of the mapping (map:). A stack has its own terms too.
    public static Property term(String name) {
        return ResourceFactory.createProperty(MAP, name);
    }

    // What the mapping says about a part of the model.
    public Optional<RDFNode> mapped(Resource part, Property term) {
        return Optional.ofNullable(mapping.getProperty(part, term)).map(Statement::getObject);
    }

    // What the mapping says about the model as a whole.
    public Optional<RDFNode> setting(Property term) {
        return values(mapping, term).findFirst();
    }

    // Stops at a term of app: or sh: that the generator does not read from this part of the model: the
    // generated code would not do what the model says.
    public static void onlyKnown(Resource part, Set<Property> known) {
        for (var statement : statements(part)) {
            var term = statement.getPredicate();
            if (List.of(APP, SH).contains(term.getNameSpace()) && !known.contains(term))
                throw new Unsupported("Not generated yet: " + (term.getNameSpace().equals(APP) ? "app:" : "sh:")
                        + term.getLocalName() + " of " + part);
        }
    }

    private static List<Table> ordered(List<Table> tables) {
        var ordered = new ArrayList<Table>();
        while (ordered.size() < tables.size()) {
            var ready = ordered.stream().map(Table::entity).collect(Collectors.toSet());
            ordered.add(tables.stream().filter(t -> !ready.contains(t.entity()))
                    .filter(t -> t.columns().stream().filter(Column::reference).map(c -> c.target().orElseThrow())
                            .allMatch(target -> target.equals(t.entity()) || ready.contains(target)))
                    .findFirst().orElseThrow(() -> new Unsupported("Tables that refer to each other in a circle, or to a thing "
                            + "that is not an entity: " + tables.stream().filter(t -> !ready.contains(t.entity())).map(Table::name).toList())));
        }
        return ordered;
    }

    private Table read(Resource entity) {
        var nodeShapes = subjects(model, SH_TARGET_CLASS, entity).toList();
        var shapes = new LinkedHashMap<Property, List<Resource>>();
        for (var nodeShape : nodeShapes) {
            onlyKnown(nodeShape, NODE_SHAPE);
            for (var shape : resources(nodeShape, SH_PROPERTY)) {
                var path = resource(shape, SH_PATH).filter(Resource::isURIResource)
                        .orElseThrow(() -> new Unsupported("A property shape of " + entity + " whose path is not one property"));
                onlyKnown(shape, PROPERTY_SHAPE);
                shapes.computeIfAbsent(path.as(Property.class), p -> new ArrayList<>()).add(shape);
            }
        }
        var rules = nodeShapes.stream().flatMap(shape -> resources(shape, SH_RULE).stream())
                .map(rule -> string(rule, SH_CONSTRUCT)).toList();
        var columns = new ArrayList<Column>();
        var derived = new ArrayList<Derived>();
        shapes.forEach((property, own) -> {
            if (property.hasProperty(RDF.type, DERIVED)) derived.add(derived(property, own, rules));
            else columns.add(column(property, own));
        });
        columns.sort(Comparator.comparingInt(Column::order).thenComparing(Column::name));
        derived.sort(Comparator.comparing(Derived::name));
        return new Table(entity, name(entity, MAP_TABLE, ""), entity.hasProperty(RDF.type, EXTERNAL),
                List.copyOf(columns), List.copyOf(derived));
    }

    private Derived derived(Property property, List<Resource> shapes, List<String> rules) {
        return new Derived(property, name(property, MAP_COLUMN, ""),
                first(shapes, SH_DATATYPE).map(type -> type.asResource().getURI()).orElse(XSD.integer.getURI()),
                rules.stream().filter(rule -> constructs(rule, property)).findFirst()
                        .orElseThrow(() -> new Unsupported("A derived property without a rule: " + property)));
    }

    private Column column(Property property, List<Resource> shapes) {
        var target = first(shapes, SH_CLASS).map(RDFNode::asResource);
        var datatype = first(shapes, SH_DATATYPE).map(type -> type.asResource().getURI());
        var roles = model.contains(null, ROLE_PROPERTY, property);
        if (datatype.isEmpty() && target.isEmpty() && !roles)
            throw new Unsupported("A property without sh:datatype or sh:class: " + property);
        if (!number(shapes, SH_MAX_COUNT).equals(Optional.of(1)))
            throw new Unsupported("A property that can have more than one value (no sh:maxCount 1): " + property);
        return new Column(property, name(property, MAP_COLUMN, target.isPresent() && !roles ? "_id" : ""), datatype, target,
                number(shapes, SH_MIN_COUNT).orElse(0) > 0,
                number(shapes, SH_MIN_LENGTH), number(shapes, SH_MAX_LENGTH), lexical(shapes, SH_PATTERN),
                lexical(shapes, SH_MIN_INCLUSIVE), lexical(shapes, SH_MAX_INCLUSIVE), roles ? List.of() : allowed(shapes),
                shapes.stream().anyMatch(shape -> shape.hasLiteral(UNIQUE, true)), roles,
                number(shapes, SH_ORDER).orElse(Integer.MAX_VALUE));
    }

    // The rule gives the property a value: it is in the head of the CONSTRUCT.
    private static boolean constructs(String construct, Property property) {
        var head = construct.substring(0, construct.indexOf('}'));
        return head.matches("(?s).*:" + Pattern.quote(property.getLocalName()) + "\\b.*") || head.contains("<" + property.getURI() + ">");
    }

    // The name of a part in the database: that of the mapping, or the snake case of its local name. A name
    // that SQL takes without quotes, and that is not the key.
    private String name(Resource part, Property term, String suffix) {
        var name = mapped(part, term).map(value -> value.asLiteral().getString()).orElseGet(() -> snake(part.getLocalName()) + suffix);
        if (!name.matches("[a-z_][a-z0-9_]*") || RESERVED.contains(name) || name.equals("id"))
            throw new Unsupported("\"" + name + "\" cannot be a name in the database; give " + part + " map:" + term.getLocalName());
        return name;
    }

    private static String snake(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    // The values of sh:in as SQL literals.
    private static List<String> allowed(List<Resource> shapes) {
        return shapes.stream().flatMap(shape -> list(shape, SH_IN).stream()).map(value -> {
            if (!value.isLiteral()) throw new Unsupported("sh:in with a value that is not a literal: " + value);
            var literal = value.asLiteral();
            return literal.getValue() instanceof Number ? literal.getLexicalForm() : SqlTranslator.quoted(literal.getLexicalForm());
        }).toList();
    }

    private static Optional<RDFNode> first(List<Resource> shapes, Property property) {
        return shapes.stream().map(shape -> shape.getProperty(property)).filter(Objects::nonNull).map(Statement::getObject).findFirst();
    }

    private static Optional<Integer> number(List<Resource> shapes, Property property) {
        return first(shapes, property).map(value -> value.asLiteral().getInt());
    }

    private static Optional<String> lexical(List<Resource> shapes, Property property) {
        return first(shapes, property).map(value -> value.asLiteral().getLexicalForm());
    }
}

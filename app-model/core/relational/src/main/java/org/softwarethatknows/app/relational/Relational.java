package org.softwarethatknows.app.relational;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Vocabulary;

// The model as tables and columns, by the conventions of the generator and the few exceptions of a
// mapping file (map: vocabulary):
//   table     snake case of the entity's local name, or map:table
//   column    snake case of the property's local name, "_id" after it for a reference, or map:column
//   key       "id", BIGINT from the sequence <table>_seq, which starts at map:sequenceStart
// An external entity (app:External) is a table that exists already: it is referenced, not created.
public final class Relational {

    public static final String MAP = "https://example.org/map#";
    public static final String XSD = "http://www.w3.org/2001/XMLSchema#";
    static final Property TABLE = ResourceFactory.createProperty(MAP, "table");
    static final Property COLUMN = ResourceFactory.createProperty(MAP, "column");
    static final Property SEQUENCE_START = ResourceFactory.createProperty(MAP, "sequenceStart");
    static final Property BASE_PACKAGE = ResourceFactory.createProperty(MAP, "basePackage");
    public static final Property JAVA_NAME = ResourceFactory.createProperty(MAP, "javaName");
    public static final Property ROW_TYPE = ResourceFactory.createProperty(MAP, "rowType");
    static final Property SH_PROPERTY = ResourceFactory.createProperty(Vocabulary.SH, "property");
    static final Property SH_CLASS = ResourceFactory.createProperty(Vocabulary.SH, "class");
    static final Property SH_MIN_COUNT = ResourceFactory.createProperty(Vocabulary.SH, "minCount");
    static final Property SH_MAX_LENGTH = ResourceFactory.createProperty(Vocabulary.SH, "maxLength");
    static final Property SH_MIN_LENGTH = ResourceFactory.createProperty(Vocabulary.SH, "minLength");
    static final Property SH_PATTERN = ResourceFactory.createProperty(Vocabulary.SH, "pattern");
    static final Property SH_MIN_INCLUSIVE = ResourceFactory.createProperty(Vocabulary.SH, "minInclusive");
    static final Property SH_MAX_INCLUSIVE = ResourceFactory.createProperty(Vocabulary.SH, "maxInclusive");
    static final Property SH_IN = ResourceFactory.createProperty(Vocabulary.SH, "in");
    static final Property UNIQUE = ResourceFactory.createProperty(Vocabulary.APP, "unique");
    static final Resource ENTITY = ResourceFactory.createResource(Vocabulary.APP + "Entity");
    static final Resource EXTERNAL = ResourceFactory.createResource(Vocabulary.APP + "External");
    static final Resource DERIVED = ResourceFactory.createResource(Vocabulary.APP + "Derived");
    static final Resource ROLE = ResourceFactory.createResource(Vocabulary.APP + "Role");
    static final Property CODE = ResourceFactory.createProperty(Vocabulary.APP, "code");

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
        var entities = new ArrayList<Resource>();
        entities.addAll(model.listSubjectsWithProperty(RDF.type, EXTERNAL).toList());
        entities.addAll(model.listSubjectsWithProperty(RDF.type, ENTITY).toList());
        for (var entity : entities) tables.put(entity, read(entity));
    }

    public Model model() {
        return model;
    }

    // The SHACL-SPARQL constraints of the shapes of an entity, in a fixed order (by message, then by
    // query): Jena lists statements in no fixed order, and the generated files must not change
    // from one run to the next.
    public List<Resource> constraints(Table table) {
        var sparql = ResourceFactory.createProperty(Vocabulary.SH, "sparql");
        var message = ResourceFactory.createProperty(Vocabulary.SH, "message");
        var select = ResourceFactory.createProperty(Vocabulary.SH, "select");
        return model.listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, table.entity()).toList().stream()
                .flatMap(shape -> shape.listProperties(sparql).toList().stream().map(st -> st.getResource()))
                .sorted(java.util.Comparator.comparing((Resource c) -> c.getProperty(message).getString())
                        .thenComparing(c -> c.getProperty(select).getString()))
                .toList();
    }

    public List<Table> tables() {
        return List.copyOf(tables.values());
    }

    public Table table(Resource entity) {
        var table = tables.get(entity);
        if (table == null) throw new Unsupported("Not an entity: " + entity);
        return table;
    }

    // The table whose column is the property; a derived property counts as a column of its table.
    public Optional<Table> owner(Property property) {
        return tables.values().stream()
                .filter(t -> t.column(property).isPresent()
                        || t.derived().stream().anyMatch(d -> d.property().equals(property)))
                .findFirst();
    }

    public int sequenceStart() {
        return ontologyValue(SEQUENCE_START).map(RDFNode::asLiteral).map(l -> l.getInt()).orElse(1);
    }

    public String basePackage() {
        return ontologyValue(BASE_PACKAGE).map(n -> n.asLiteral().getString())
                .orElseThrow(() -> new Unsupported("The mapping names no map:basePackage"));
    }

    private Optional<RDFNode> ontologyValue(Property property) {
        return mapping.listStatements(null, property, (RDFNode) null).toList().stream()
                .map(s -> s.getObject()).findFirst();
    }

    private Table read(Resource entity) {
        var external = entity.hasProperty(RDF.type, EXTERNAL);
        var name = mapped(entity, TABLE).orElse(snake(entity.getLocalName()));
        var byProperty = new LinkedHashMap<Property, List<Resource>>();
        var derived = new ArrayList<Derived>();
        for (var shape : model.listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, entity).toList()) {
            for (var statement : shape.listProperties(SH_PROPERTY).toList()) {
                var propertyShape = statement.getResource();
                var path = propertyShape.getPropertyResourceValue(Vocabulary.SH_PATH);
                if (path == null || !path.isURIResource()) continue;
                byProperty.computeIfAbsent(ResourceFactory.createProperty(path.getURI()), p -> new ArrayList<>()).add(propertyShape);
            }
            for (var rule : shape.listProperties(Vocabulary.SH_RULE).toList()) {
                var construct = rule.getResource().getProperty(Vocabulary.SH_CONSTRUCT).getString();
                for (var property : byProperty.keySet())
                    if (model.contains(property, RDF.type, DERIVED) && constructs(construct, property))
                        derived.add(new Derived(property, snake(property.getLocalName()),
                                first(byProperty.get(property), Vocabulary.SH_DATATYPE).map(n -> n.asResource().getURI()).orElse(XSD + "integer"),
                                construct));
            }
        }
        var columns = new ArrayList<Column>();
        for (var entry : byProperty.entrySet()) {
            var property = entry.getKey();
            if (model.contains(property, RDF.type, DERIVED)) continue;
            var shapes = entry.getValue();
            var target = first(shapes, SH_CLASS).map(RDFNode::asResource);
            var roles = isRoleProperty(property);
            var datatype = first(shapes, Vocabulary.SH_DATATYPE).map(n -> n.asResource().getURI());
            if (datatype.isEmpty() && target.isEmpty() && !roles) continue;
            var column = mapped(property, COLUMN).orElse(snake(property.getLocalName()) + (target.isPresent() && !roles ? "_id" : ""));
            columns.add(new Column(property, column, datatype, target, int0(shapes, SH_MIN_COUNT) > 0,
                    integer(shapes, SH_MIN_LENGTH), integer(shapes, SH_MAX_LENGTH),
                    first(shapes, SH_PATTERN).map(n -> n.asLiteral().getString()),
                    first(shapes, SH_MIN_INCLUSIVE).map(n -> n.asLiteral().getLexicalForm()),
                    first(shapes, SH_MAX_INCLUSIVE).map(n -> n.asLiteral().getLexicalForm()),
                    shapes.stream().anyMatch(s -> s.hasLiteral(UNIQUE, true)), roles,
                    integer(shapes, Vocabulary.SH_ORDER).orElse(999)));
        }
        columns.sort(Comparator.comparingInt(Column::order));
        return new Table(entity, name, external, List.copyOf(columns), List.copyOf(derived));
    }

    private boolean isRoleProperty(Property property) {
        return model.listStatements(null, Vocabulary.ROLE_PROPERTY, property).hasNext();
    }

    // The role codes a role column may hold.
    public List<String> roleCodes() {
        return model.listSubjectsWithProperty(RDF.type, ROLE).toList().stream()
                .map(r -> r.getProperty(CODE).getString()).sorted().collect(Collectors.toList());
    }

    private static boolean constructs(String construct, Property property) {
        var head = construct.substring(0, construct.indexOf('}'));
        return head.contains(":" + property.getLocalName()) || head.contains("<" + property.getURI() + ">");
    }

    public Optional<String> mapped(Resource resource, Property property) {
        return Optional.ofNullable(mapping.getResource(resource.getURI()).getProperty(property)).map(s -> s.getString());
    }

    public Optional<Resource> mappedResource(Resource resource, Property property) {
        return Optional.ofNullable(mapping.getResource(resource.getURI()).getPropertyResourceValue(property));
    }

    private static Optional<RDFNode> first(List<Resource> shapes, Property property) {
        return shapes.stream().map(s -> s.getProperty(property)).filter(java.util.Objects::nonNull).map(s -> s.getObject()).findFirst();
    }

    private static Optional<Integer> integer(List<Resource> shapes, Property property) {
        return first(shapes, property).map(n -> n.asLiteral().getInt());
    }

    private static int int0(List<Resource> shapes, Property property) {
        return integer(shapes, property).orElse(0);
    }

    public static String snake(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
    }

    // What the generator cannot do yet: it stops, and says what, rather than write wrong code.
    public static final class Unsupported extends RuntimeException {
        public Unsupported(String message) {
            super(message);
        }
    }
}

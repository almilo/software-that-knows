package org.softwarethatknows.app.core;

import static org.softwarethatknows.app.core.Vocabulary.SH_DECLARE;
import static org.softwarethatknows.app.core.Vocabulary.SH_NAMESPACE;
import static org.softwarethatknows.app.core.Vocabulary.SH_PREFIX;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDFS;

// How the core and the stacks read an RDF model: the values of a property, in an order that does not
// change from run to run (Jena gives statements in no fixed order).
public final class Rdf {

    private Rdf() {}

    public static Model read(List<String> files) {
        var model = ModelFactory.createDefaultModel();
        files.forEach(file -> RDFDataMgr.read(model, file));
        return model;
    }

    public static List<Statement> statements(Resource subject) {
        return sorted(subject.listProperties().toList());
    }

    public static List<Statement> statements(Resource subject, Property property) {
        return sorted(subject.listProperties(property).toList());
    }

    private static List<Statement> sorted(List<Statement> statements) {
        return statements.stream().sorted(Comparator.comparing((Statement s) -> s.getPredicate().getURI())
                .thenComparing(s -> s.getObject().isAnon() ? "" : s.getObject().toString())).toList();
    }

    // The resources that a property names, by IRI (blank nodes in no fixed order).
    public static List<Resource> resources(Resource subject, Property property) {
        return subject.listProperties(property).toList().stream().map(Statement::getResource)
                .sorted(Comparator.comparing(r -> r.isAnon() ? "" : r.getURI())).toList();
    }

    public static Optional<Resource> resource(Resource subject, Property property) {
        return Optional.ofNullable(subject.getPropertyResourceValue(property));
    }

    // The items of an RDF list; without the property, none.
    public static List<RDFNode> list(Resource subject, Property property) {
        return resource(subject, property).map(head -> head.as(RDFList.class).asJavaList()).orElse(List.of());
    }

    // The text of a property: in English, if there is more than one.
    public static Optional<String> text(Resource subject, Property property) {
        var all = subject.listProperties(property).toList().stream().map(Statement::getObject)
                .filter(RDFNode::isLiteral).map(RDFNode::asLiteral).toList();
        return all.stream().filter(l -> l.getLanguage().equals("en")).findFirst()
                .or(() -> all.stream().findFirst())
                .map(Literal::getLexicalForm);
    }

    // The text of a property, empty without the property.
    public static String string(Resource subject, Property property) {
        return text(subject, property).orElse("");
    }

    public static Optional<Integer> integer(Resource subject, Property property) {
        return Optional.ofNullable(subject.getProperty(property)).map(Statement::getInt);
    }

    public static String label(Resource resource) {
        return text(resource, RDFS.label).orElseGet(() -> resource.isAnon() ? "?" : resource.getLocalName());
    }

    // The subjects of all statements with the property and the value; a value of null is any value.
    public static Stream<Resource> subjects(Model model, Property property, RDFNode value) {
        return model.listStatements(null, property, value).toList().stream().map(Statement::getSubject).distinct();
    }

    // The values of a property in the whole model.
    public static Stream<RDFNode> values(Model model, Property property) {
        return model.listStatements(null, property, (RDFNode) null).toList().stream().map(Statement::getObject);
    }

    // The properties of a SHACL path: one property, or a list of properties (a sequence path).
    public static List<Property> steps(RDFNode path) {
        var steps = path.isURIResource() ? List.of(path) : path.as(RDFList.class).asJavaList();
        return steps.stream().map(step -> step.as(Property.class)).toList();
    }

    // The steps of a SHACL path as SPARQL: each is a property, or a property read backwards (sh:inversePath).
    public static String sparql(RDFNode path) {
        var steps = path.canAs(RDFList.class) ? path.as(RDFList.class).asJavaList() : List.of(path);
        return steps.stream().map(step -> inverse(step).map(p -> "^<" + p.getURI() + ">").orElseGet(() -> "<" + step + ">"))
                .collect(Collectors.joining("/"));
    }

    // The property that a step of a path reads backwards.
    public static Optional<Property> inverse(RDFNode step) {
        return step.isAnon() ? resource(step.asResource(), Vocabulary.SH_INVERSE_PATH).map(p -> p.as(Property.class)) : Optional.empty();
    }

    // The entity whose shape has the property.
    public static Optional<Resource> entityOf(Model model, Resource property) {
        return subjects(model, Vocabulary.SH_PATH, property).flatMap(shape -> subjects(model, Vocabulary.SH_PROPERTY, shape))
                .flatMap(shape -> resources(shape, Vocabulary.SH_TARGET_CLASS).stream()).findFirst();
    }

    // A value that one of the shapes of a property has for a term.
    public static Optional<RDFNode> ofShape(Model model, Resource property, Property term) {
        return subjects(model, Vocabulary.SH_PATH, property).map(shape -> shape.getProperty(term)).filter(Objects::nonNull)
                .map(Statement::getObject).findFirst();
    }

    // The property of an entity that links its rows to a row of the other entity.
    public static Optional<Property> link(Model model, Resource from, Resource to) {
        return subjects(model, Vocabulary.SH_TARGET_CLASS, from).flatMap(shape -> resources(shape, Vocabulary.SH_PROPERTY).stream())
                .filter(shape -> shape.hasProperty(Vocabulary.SH_CLASS, to))
                .map(shape -> shape.getPropertyResourceValue(Vocabulary.SH_PATH).as(Property.class)).findFirst();
    }

    // The name of a property (sh:name of its shape), or its local name. A column of a view can have a name of its own:
    // that is not the name of the property.
    public static String propertyName(Model model, Resource property) {
        return subjects(model, Vocabulary.SH_PATH, property).filter(shape -> model.contains(null, Vocabulary.SH_PROPERTY, shape)).map(shape -> text(shape, Vocabulary.SH_NAME))
                .flatMap(Optional::stream).sorted().findFirst().orElse(property.getLocalName());
    }

    // The datatype (sh:datatype) of a property, if a shape gives one.
    public static Optional<String> datatype(Model model, Resource property) {
        return subjects(model, Vocabulary.SH_PATH, property)
                .map(shape -> shape.getPropertyResourceValue(Vocabulary.SH_DATATYPE))
                .filter(Objects::nonNull).map(Resource::getURI).findFirst();
    }

    // The prefixes that the model declares for its queries (sh:declare), as SPARQL.
    public static String prefixes(Model model) {
        return values(model, SH_DECLARE).map(RDFNode::asResource)
                .map(d -> "PREFIX " + d.getProperty(SH_PREFIX).getString() + ": <" + d.getProperty(SH_NAMESPACE).getString() + ">\n")
                .distinct().sorted().collect(Collectors.joining());
    }
}

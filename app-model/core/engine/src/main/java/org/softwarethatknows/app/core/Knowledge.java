package org.softwarethatknows.app.core;

import static org.softwarethatknows.app.core.Rdf.integer;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

// A domain model, read through the application vocabulary (core/vocabulary/app.ttl). It knows the
// vocabulary and nothing about a domain.
public final class Knowledge {

    public record State(Resource iri, Resource entity, String ask) {}

    public record Rule(Resource entity, int order, String construct) {}

    public record Access(Resource entity, Resource role, Optional<String> when) {}

    public record Creation(String variable, Resource entity) {}

    // The message after an action: a text with {?name} for the values of the first row of a query.
    public record Confirmation(Optional<String> select, String text) {}

    public record Action(
            Resource iri,
            List<Resource> actors,
            Optional<Resource> target,
            Optional<Resource> inState,
            List<String> preconditions,
            List<Property> inputs,
            List<Creation> creates,
            String effect,
            Optional<Confirmation> confirmation) {}

    public record Column(String path, String name) {}

    public record Order(String path, boolean descending, boolean ignoreCase) {}

    public record View(
            Resource iri,
            List<Resource> actors,
            Resource shows,
            Optional<Resource> inState,
            List<Column> columns,
            List<String> searchOn,
            List<Order> orderBy,
            String emptyText,
            Optional<String> noMatchText,
            List<Resource> rowActions,
            List<Resource> viewActions) {}

    private final Model model;
    private final String prefixes;
    private final Resource accountClass;
    private final Property roleProperty;
    private final Optional<Resource> collation;
    private final List<State> states;
    private final List<Rule> rules;
    private final List<Access> access;
    private final Map<Resource, Action> actions;
    private final Map<Resource, View> views;

    public Knowledge(Model model) {
        this.model = model;
        this.prefixes = Rdf.prefixes(model);
        this.accountClass = values(model, ACCOUNT_CLASS).findFirst().orElseThrow().asResource();
        this.roleProperty = values(model, ROLE_PROPERTY).findFirst().orElseThrow().as(Property.class);
        this.collation = values(model, COLLATION).findFirst().map(RDFNode::asResource);
        this.states = subjects(model, RDF.type, STATE).map(this::readState).toList();
        this.rules = subjects(model, SH_RULE, null)
                .flatMap(shape -> resources(shape, SH_RULE).stream().map(rule -> readRule(shape, rule)))
                .sorted(Comparator.comparingInt(Rule::order)).toList();
        this.access = subjects(model, READABLE_BY, null)
                .flatMap(shape -> resources(shape, READABLE_BY).stream().map(rule -> readAccess(shape, rule))).toList();
        this.actions = subjects(model, RDF.type, ACTION).collect(Collectors.toMap(Function.identity(), this::readAction));
        this.views = subjects(model, RDF.type, VIEW).collect(Collectors.toMap(Function.identity(), this::readView));
    }

    public static Knowledge load(Path... files) {
        return new Knowledge(Rdf.read(Arrays.stream(files).map(Path::toString).toList()));
    }

    public Model model() {
        return model;
    }

    public Resource accountClass() {
        return accountClass;
    }

    public Property roleProperty() {
        return roleProperty;
    }

    public Optional<Resource> collation() {
        return collation;
    }

    public List<State> states() {
        return states;
    }

    public List<Rule> rules() {
        return rules;
    }

    public List<Access> access(Resource entity, Resource role) {
        return access.stream().filter(a -> a.entity().equals(entity) && a.role().equals(role)).toList();
    }

    public Action action(Resource iri) {
        return Optional.ofNullable(actions.get(iri)).orElseThrow(() -> new IllegalArgumentException("Not an action: " + iri));
    }

    public View view(Resource iri) {
        return Optional.ofNullable(views.get(iri)).orElseThrow(() -> new IllegalArgumentException("Not a view: " + iri));
    }

    private State readState(Resource state) {
        return new State(state, state.getPropertyResourceValue(STATE_OF), query(state.getPropertyResourceValue(CONDITION), SH_ASK));
    }

    private Rule readRule(Resource shape, Resource rule) {
        return new Rule(shape.getPropertyResourceValue(SH_TARGET_CLASS), integer(rule, SH_ORDER).orElse(0), query(rule, SH_CONSTRUCT));
    }

    private Access readAccess(Resource shape, Resource rule) {
        return new Access(shape.getPropertyResourceValue(SH_TARGET_CLASS), rule.getPropertyResourceValue(ROLE),
                resource(rule, WHEN).map(when -> query(when, SH_ASK)));
    }

    private Action readAction(Resource action) {
        return new Action(
                action,
                resources(action, ACTOR),
                resource(action, TARGET),
                resource(action, IN_STATE),
                resources(action, PRECONDITION).stream().map(node -> query(node, SH_ASK)).toList(),
                list(action, INPUT).stream().map(node -> node.as(Property.class)).toList(),
                resources(action, CREATES).stream()
                        .map(node -> new Creation(text(node, VARIABLE).orElseThrow(), node.getPropertyResourceValue(CLASS))).toList(),
                action.getProperty(EFFECT).getString(),
                resource(action, CONFIRMATION).map(node -> new Confirmation(
                        node.hasProperty(SH_SELECT) ? Optional.of(query(node, SH_SELECT)) : Optional.empty(),
                        text(node, RDFS.label).orElseThrow())));
    }

    private View readView(Resource view) {
        return new View(
                view,
                resources(view, ACTOR),
                view.getPropertyResourceValue(SHOWS),
                resource(view, IN_STATE),
                list(view, COLUMN).stream().map(RDFNode::asResource).map(this::readColumn).toList(),
                list(view, SEARCH_ON).stream().map(Knowledge::path).toList(),
                list(view, ORDER_BY).stream().map(RDFNode::asResource)
                        .map(key -> new Order(path(key.getProperty(SH_PATH).getObject()),
                                key.hasLiteral(DESCENDING, true), key.hasLiteral(IGNORE_CASE, true)))
                        .toList(),
                text(view, EMPTY_TEXT).orElse(""),
                text(view, NO_MATCH_TEXT),
                resources(view, ROW_ACTION),
                resources(view, VIEW_ACTION));
    }

    // The name of a column: its sh:name, or that of its property; a path of several steps has none.
    private Column readColumn(Resource column) {
        var path = column.getProperty(SH_PATH).getObject();
        return new Column(path(path), text(column, SH_NAME)
                .orElseGet(() -> path.isURIResource() ? Rdf.propertyName(model, path.asResource()) : ""));
    }

    // A SHACL path as a SPARQL property path.
    private static String path(RDFNode path) {
        return Rdf.steps(path).stream().map(step -> "<" + step.getURI() + ">").collect(Collectors.joining("/"));
    }

    private String query(Resource node, Property property) {
        return prefixes + node.getProperty(property).getString();
    }
}

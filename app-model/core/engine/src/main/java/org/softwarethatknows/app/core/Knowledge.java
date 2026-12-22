package org.softwarethatknows.app.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

// A domain model, read through the application vocabulary (core/vocabulary/app.ttl). It knows the
// vocabulary and nothing about a domain.
public final class Knowledge {

    public record State(Resource iri, Resource entity, String ask) {}

    public record Rule(Resource entity, int order, String construct) {}

    public record Access(Resource entity, Resource role, Optional<String> when) {}

    public record Refusal(String ask, Resource finding) {}

    public record Creation(String variable, Resource entity) {}

    // The message after an action: a text with {?name} for the values of the first row of a query.
    public record Confirmation(Optional<String> select, String text) {}

    public record Action(
            Resource iri,
            Set<Resource> actors,
            Optional<Resource> target,
            Optional<Resource> inState,
            List<String> preconditions,
            List<Property> inputs,
            List<Creation> creates,
            List<Refusal> refusals,
            String effect,
            Optional<Confirmation> confirmation) {}

    public record Column(String path, String name) {}

    public record Order(String path, boolean descending, boolean ignoreCase) {}

    public record View(
            Resource iri,
            Set<Resource> actors,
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
    private final Resource accountClass;
    private final Property roleProperty;
    private final Optional<Resource> collation;
    private final List<State> states = new ArrayList<>();
    private final List<Rule> rules = new ArrayList<>();
    private final List<Access> access = new ArrayList<>();
    private final Map<Resource, Action> actions = new LinkedHashMap<>();
    private final Map<Resource, View> views = new LinkedHashMap<>();

    private Knowledge(Model model) {
        this.model = model;
        var ontology = model.listSubjectsWithProperty(Vocabulary.ACCOUNT_CLASS)
                .toList()
                .getFirst();
        this.accountClass = ontology.getPropertyResourceValue(Vocabulary.ACCOUNT_CLASS);
        this.roleProperty = model.createProperty(
                ontology.getPropertyResourceValue(Vocabulary.ROLE_PROPERTY).getURI());
        this.collation = Optional.ofNullable(ontology.getPropertyResourceValue(Vocabulary.COLLATION));
        readStates();
        readRules();
        readAccess();
        readActions();
        readViews();
    }

    public static Knowledge load(Path... files) {
        var model = ModelFactory.createDefaultModel();
        for (var file : files) RDFDataMgr.read(model, file.toString());
        return new Knowledge(model);
    }

    public Model model() {
        return model;
    }

    public Resource accountClass() {
        return accountClass;
    }

    public Optional<Resource> collation() {
        return collation;
    }

    public Property roleProperty() {
        return roleProperty;
    }

    public List<State> states() {
        return states;
    }

    public List<Rule> rules() {
        return rules;
    }

    public List<Access> access(Resource entity, Resource role) {
        return access.stream()
                .filter(a -> a.entity().equals(entity) && a.role().equals(role))
                .toList();
    }

    public Action action(Resource iri) {
        var action = actions.get(iri);
        if (action == null) throw new IllegalArgumentException("Not an action: " + iri);
        return action;
    }

    public View view(Resource iri) {
        var view = views.get(iri);
        if (view == null) throw new IllegalArgumentException("Not a view: " + iri);
        return view;
    }

    // The datatype (sh:datatype) of the shape of a property, if it has one.
    public Optional<String> datatype(Property property) {
        return model.listSubjectsWithProperty(Vocabulary.SH_PATH, property).toList().stream()
                .map(shape -> shape.getPropertyResourceValue(Vocabulary.SH_DATATYPE))
                .filter(java.util.Objects::nonNull)
                .map(Resource::getURI)
                .findFirst();
    }

    // The English label of a resource: the message of a finding, the name of a column.
    public String label(Resource resource) {
        return text(resource, RDFS.label).orElse(resource.getLocalName());
    }

    private void readStates() {
        for (var state : model.listSubjectsWithProperty(RDF.type, Vocabulary.STATE).toList()) {
            states.add(new State(
                    state,
                    state.getPropertyResourceValue(Vocabulary.STATE_OF),
                    query(state.getPropertyResourceValue(Vocabulary.CONDITION), Vocabulary.SH_ASK)));
        }
    }

    private void readRules() {
        for (var statement : model.listStatements(null, Vocabulary.SH_RULE, (RDFNode) null).toList()) {
            var shape = statement.getSubject();
            var rule = statement.getResource();
            var entity = shape.getPropertyResourceValue(Vocabulary.SH_TARGET_CLASS);
            var order = rule.hasProperty(Vocabulary.SH_ORDER)
                    ? rule.getProperty(Vocabulary.SH_ORDER).getInt()
                    : 0;
            rules.add(new Rule(entity, order, query(rule, Vocabulary.SH_CONSTRUCT)));
        }
        rules.sort(Comparator.comparingInt(Rule::order));
    }

    private void readAccess() {
        for (var statement : model.listStatements(null, Vocabulary.READABLE_BY, (RDFNode) null).toList()) {
            var entity = statement.getSubject().getPropertyResourceValue(Vocabulary.SH_TARGET_CLASS);
            var rule = statement.getResource();
            var when = Optional.ofNullable(rule.getPropertyResourceValue(Vocabulary.WHEN))
                    .map(node -> query(node, Vocabulary.SH_ASK));
            access.add(new Access(entity, rule.getPropertyResourceValue(Vocabulary.ROLE), when));
        }
    }

    private void readActions() {
        for (var action : model.listSubjectsWithProperty(RDF.type, Vocabulary.ACTION).toList()) {
            var refusals = action.listProperties(Vocabulary.REFUSED_WHEN).toList().stream()
                    .map(Statement::getResource)
                    .map(r -> new Refusal(
                            query(r, Vocabulary.SH_ASK), r.getPropertyResourceValue(Vocabulary.FINDING)))
                    .toList();
            var creates = action.listProperties(Vocabulary.CREATES).toList().stream()
                    .map(Statement::getResource)
                    .map(c -> new Creation(
                            c.getProperty(Vocabulary.VARIABLE).getString(),
                            c.getPropertyResourceValue(Vocabulary.CLASS)))
                    .toList();
            var inputs = list(action, Vocabulary.INPUT).stream()
                    .map(node -> model.createProperty(node.asResource().getURI()))
                    .toList();
            var preconditions = action.listProperties(Vocabulary.PRECONDITION).toList().stream()
                    .map(s -> query(s.getResource(), Vocabulary.SH_ASK))
                    .toList();
            var confirmation = Optional.ofNullable(action.getPropertyResourceValue(Vocabulary.CONFIRMATION))
                    .map(c -> new Confirmation(
                            c.hasProperty(Vocabulary.SH_SELECT) ? Optional.of(query(c, Vocabulary.SH_SELECT)) : Optional.empty(),
                            text(c, RDFS.label).orElseThrow()));
            actions.put(action, new Action(
                    action,
                    resources(action, Vocabulary.ACTOR),
                    Optional.ofNullable(action.getPropertyResourceValue(Vocabulary.TARGET)),
                    Optional.ofNullable(action.getPropertyResourceValue(Vocabulary.IN_STATE)),
                    preconditions,
                    inputs,
                    creates,
                    refusals,
                    action.getProperty(Vocabulary.EFFECT).getString(),
                    confirmation));
        }
    }

    private void readViews() {
        for (var view : model.listSubjectsWithProperty(RDF.type, Vocabulary.VIEW).toList()) {
            var columns = list(view, Vocabulary.COLUMN).stream()
                    .map(RDFNode::asResource)
                    .map(c -> {
                        var path = c.getProperty(Vocabulary.SH_PATH).getObject();
                        var name = text(c, Vocabulary.SH_NAME).orElseGet(() -> nameOf(path));
                        return new Column(Paths.sparql(path), name);
                    })
                    .toList();
            var orderBy = list(view, Vocabulary.ORDER_BY).stream()
                    .map(RDFNode::asResource)
                    .map(o -> new Order(
                            Paths.sparql(o.getProperty(Vocabulary.SH_PATH).getObject()),
                            o.hasLiteral(Vocabulary.DESCENDING, true),
                            o.hasLiteral(Vocabulary.IGNORE_CASE, true)))
                    .toList();
            views.put(view, new View(
                    view,
                    resources(view, Vocabulary.ACTOR),
                    view.getPropertyResourceValue(Vocabulary.SHOWS),
                    Optional.ofNullable(view.getPropertyResourceValue(Vocabulary.IN_STATE)),
                    columns,
                    list(view, Vocabulary.SEARCH_ON).stream().map(Paths::sparql).toList(),
                    orderBy,
                    text(view, Vocabulary.EMPTY_TEXT).orElse(""),
                    text(view, Vocabulary.NO_MATCH_TEXT),
                    resources(view, Vocabulary.ROW_ACTION).stream().toList(),
                    resources(view, Vocabulary.VIEW_ACTION).stream().toList()));
        }
    }

    // The sh:name of the shape of a property; a path of several steps has none.
    private String nameOf(RDFNode path) {
        if (!path.isURIResource()) return "";
        return model.listSubjectsWithProperty(Vocabulary.SH_PATH, path).toList().stream()
                .map(shape -> text(shape, Vocabulary.SH_NAME))
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(path.asResource().getLocalName());
    }

    // A query of the model (sh:ask, sh:construct) with the prefixes that its node declares through
    // sh:prefixes, and the ontologies that those import.
    private String query(Resource node, Property property) {
        var prefixes = new LinkedHashMap<String, String>();
        var seen = new HashSet<Resource>();
        var todo = new ArrayList<Resource>();
        node.listProperties(Vocabulary.SH_PREFIXES).forEach(s -> todo.add(s.getResource()));
        while (!todo.isEmpty()) {
            var ontology = todo.removeLast();
            if (!seen.add(ontology)) continue;
            ontology.listProperties(Vocabulary.SH_DECLARE).forEach(s -> {
                var declaration = s.getResource();
                prefixes.put(
                        declaration.getProperty(Vocabulary.SH_PREFIX).getString(),
                        declaration.getProperty(Vocabulary.SH_NAMESPACE).getString());
            });
            ontology.listProperties(OWL.imports).forEach(s -> todo.add(s.getResource()));
        }
        var text = new StringBuilder();
        prefixes.forEach((prefix, namespace) ->
                text.append("PREFIX ").append(prefix).append(": <").append(namespace).append(">\n"));
        return text.append(node.getProperty(property).getString()).toString();
    }

    private Set<Resource> resources(Resource subject, Property property) {
        var result = new java.util.LinkedHashSet<Resource>();
        subject.listProperties(property).forEach(s -> result.add(s.getResource()));
        return result;
    }

    private List<RDFNode> list(Resource subject, Property property) {
        var head = subject.getPropertyResourceValue(property);
        return head == null ? List.of() : head.as(RDFList.class).asJavaList();
    }

    private Optional<String> text(Resource subject, Property property) {
        var all = subject.listProperties(property).toList().stream()
                .map(Statement::getObject)
                .filter(RDFNode::isLiteral)
                .map(RDFNode::asLiteral)
                .toList();
        return all.stream()
                .filter(l -> l.getLanguage().equals("en"))
                .findFirst()
                .or(() -> all.stream().findFirst())
                .map(Literal::getLexicalForm);
    }
}

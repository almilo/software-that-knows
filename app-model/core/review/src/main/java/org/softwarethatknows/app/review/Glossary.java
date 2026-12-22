package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.integer;
import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.article;
import static org.softwarethatknows.app.review.English.capital;
import static org.softwarethatknows.app.review.English.plural;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Names.quoted;
import static org.softwarethatknows.app.review.Sentence.notYet;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Rdf;

// The domain glossary of a model: each entity, state, calculated value, role, view and action with its name and
// its definition, written from the shapes, the conditions and the rules. It stands on its own. The terms
// of an original glossary (app:Glossary) stand beside the parts that come from them and have their names.
final class Glossary {

    // The kinds of parts, and how the page names them.
    private static final Map<Resource, String> KINDS = new LinkedHashMap<>();

    static {
        KINDS.put(ENTITY, "entity");
        KINDS.put(EXTERNAL, "entity");
        KINDS.put(STATE, "state");
        KINDS.put(DERIVED, "calculated value");
        KINDS.put(ROLE_CLASS, "role");
        KINDS.put(VIEW, "view");
        KINDS.put(DETAILS, "page");
        KINDS.put(ACTION, "action");
    }

    private final Model model;
    private final Names names;
    private final Queries queries;
    private final RuleText rules;

    Glossary(Model model, Names names, Queries queries, RuleText rules) {
        this.model = model;
        this.names = names;
        this.queries = queries;
        this.rules = rules;
    }

    // The passages of the original glossary, by name.
    List<Resource> originalTerms() {
        return subjects(model, RDF.type, GLOSSARY)
                .flatMap(document -> subjects(model, WAS_QUOTED_FROM, document))
                .sorted(Comparator.comparing(Rdf::label)).toList();
    }

    // "Glossary, Hold" -> "Hold": the name of the passage without that of its document.
    static String originalName(Resource term) {
        var document = label(term.getPropertyResourceValue(WAS_QUOTED_FROM)) + ", ";
        return label(term).startsWith(document) ? label(term).substring(document.length()) : label(term);
    }

    // The parts that come from a term.
    List<Resource> parts(Resource term) {
        return parts().stream().filter(part -> part.hasProperty(WAS_DERIVED_FROM, term)).toList();
    }

    // The rules that come from a term.
    List<Sentence> rules(Resource term) {
        return values(model, SH_SPARQL).map(RDFNode::asResource).filter(rule -> rule.hasProperty(WAS_DERIVED_FROM, term))
                .map(rules::rule).map(rule -> new Sentence("Rule: " + rule.html(), rule.reads(), rule.extra())).toList();
    }

    // All parts, by kind.
    List<Resource> parts() {
        return KINDS.keySet().stream().flatMap(kind -> subjects(model, RDF.type, kind).sorted(Comparator.comparing(Rdf::label))).distinct().toList();
    }

    // The term that has the name of the part, or else the first one that the part comes from.
    Optional<Resource> original(Resource part) {
        var terms = originalTerms().stream().filter(term -> part.hasProperty(WAS_DERIVED_FROM, term)).toList();
        var name = name(part).toLowerCase(Locale.ROOT);
        return terms.stream().filter(term -> Stream.of(originalName(term), plural(originalName(term))).anyMatch(name::equalsIgnoreCase))
                .findFirst().or(() -> terms.stream().findFirst());
    }

    // "Hold", "Open hold", "Take"
    String name(Resource part) {
        return capital(part.hasProperty(RDF.type, STATE) ? names.inState(part) : label(part));
    }

    String kind(Resource part) {
        return KINDS.entrySet().stream().filter(kind -> part.hasProperty(RDF.type, kind.getKey())).findFirst().orElseThrow().getValue();
    }

    // The kind of the part is one of the statements that lead to its definition.
    Sentence definition(Resource part) {
        var text = text(part);
        var kinds = statements(part, RDF.type).stream().filter(type -> KINDS.containsKey(type.getResource()));
        return new Sentence(text.html(), Stream.concat(kinds, text.reads().stream()).toList(), text.extra());
    }

    private Sentence text(Resource part) {
        return switch (kind(part)) {
            case "entity" -> entity(part);
            case "state" -> state(part);
            case "calculated value" -> rules.definition(part)
                    .orElseGet(() -> new Sentence(notYet("a rule calculates " + names.quoted(part) + "."), List.of(), Sentence.sources(part)));
            case "role" -> role(part);
            case "view" -> new Sentence("A view that lists " + target(part, SHOWS, English::plural) + ".", reads(part, SHOWS, IN_STATE), Sentence.sources(part));
            case "page" -> new Sentence("A page that shows one " + target(part, SHOWS, UnaryOperator.identity()) + ".", reads(part, SHOWS), Sentence.sources(part));
            default -> action(part);
        };
    }

    // "A record with one item, one holder and the date and time «Taken». It can also have ..."
    private Sentence entity(Resource entity) {
        // A property can have more than one shape: the first one in sh:order has its type.
        var all = subjects(model, SH_TARGET_CLASS, entity).flatMap(shape -> resources(shape, SH_PROPERTY).stream())
                .filter(shape -> shape.hasProperty(SH_MAX_COUNT) || shape.hasProperty(SH_MIN_COUNT))
                .sorted(Comparator.comparing((Resource shape) -> integer(shape, SH_ORDER).orElse(Integer.MAX_VALUE))
                        .thenComparing(shape -> String.valueOf(shape.getPropertyResourceValue(SH_PATH))))
                .toList();
        var shapes = all.stream().filter(shape -> all.stream().filter(other -> samePath(shape, other)).findFirst().orElseThrow().equals(shape)).toList();
        var calculated = shapes.stream().filter(shape -> shape.getPropertyResourceValue(SH_PATH).hasProperty(RDF.type, DERIVED)).toList();
        var stored = shapes.stream().filter(shape -> !calculated.contains(shape))
                .collect(Collectors.partitioningBy(shape -> all.stream().anyMatch(other -> samePath(shape, other) && integer(other, SH_MIN_COUNT).orElse(0) > 0)));
        var text = Stream.of(
                        "A record" + (stored.get(true).isEmpty() ? "" : " with " + properties(stored.get(true))),
                        stored.get(false).isEmpty() ? "" : "It can also have " + properties(stored.get(false)),
                        calculated.isEmpty() ? "" : "The application calculates its " + properties(calculated),
                        entity.hasProperty(RDF.type, EXTERNAL) ? "Another part of the system owns these records" : "")
                .filter(part -> !part.isEmpty()).map(part -> part + ".").collect(Collectors.joining(" "));
        return new Sentence(text, shapes.stream().map(shape -> shape.getProperty(SH_PATH)).toList(), Sentence.sources(entity));
    }

    private static boolean samePath(Resource shape, Resource other) {
        return shape.getPropertyResourceValue(SH_PATH).equals(other.getPropertyResourceValue(SH_PATH));
    }

    // "one item" for a link to an item, "one person («Holder»)" if the link has another name.
    private String properties(List<Resource> shapes) {
        return series(shapes.stream().map(shape -> {
            var property = shape.getPropertyResourceValue(SH_PATH);
            return resource(shape, SH_CLASS)
                    .map(entity -> "one " + noun(entity) + (names.noun(entity).equalsIgnoreCase(Rdf.propertyName(model, property)) ? "" : " (" + names.quoted(property) + ")"))
                    .orElseGet(() -> value(property));
        }).toList(), "and");
    }

    // "the date and time «Taken»", "«Title»"
    private String value(Resource property) {
        return switch (names.datatype(List.of(property))) {
            case "dateTime" -> "the date and time ";
            case "date" -> "the date ";
            default -> "";
        } + names.quoted(property);
    }

    private Sentence state(Resource state) {
        var one = capital(one(state.getPropertyResourceValue(STATE_OF)));
        var reads = List.of(state.getPropertyResourceValue(CONDITION).getProperty(SH_ASK));
        return queries.stateProperty(state, true).map(property -> " without " + value(property))
                .or(() -> queries.stateProperty(state, false).map(property -> " with " + value(property)))
                .map(text -> new Sentence(one + text + ".", reads, Sentence.sources(state)))
                .orElseGet(() -> rules.state(state, names.noun(state.getPropertyResourceValue(STATE_OF)), new HashSet<>()));
    }

    private Sentence role(Resource role) {
        var reads = subjects(model, ACTOR, role).flatMap(part -> statements(part, ACTOR).stream())
                .filter(statement -> statement.getResource().equals(role)).toList();
        var can = Stream.of(labels(reads, VIEW, "open the view"), labels(reads, DETAILS, "open the page"), labels(reads, ACTION, "do the action")).filter(text -> !text.isEmpty()).toList();
        var account = subjects(model, ACCOUNT_CLASS, null).findFirst()
                .flatMap(ontology -> resource(ontology, ACCOUNT_CLASS)).map(names::noun).map(English::article).orElse("the persons who use the application");
        return new Sentence("A role of " + account + "." + (can.isEmpty() ? "" : " A person with this role can " + series(can, "and") + "."),
                reads, Sentence.sources(role));
    }

    private static String labels(List<Statement> actors, Resource kind, String can) {
        var labels = actors.stream().map(Statement::getSubject).filter(part -> part.hasProperty(RDF.type, kind))
                .sorted(Comparator.comparing(Rdf::label)).map(part -> link(part, quoted(label(part)))).toList();
        return labels.isEmpty() ? "" : can + (labels.size() > 1 ? "s " : " ") + series(labels, "and");
    }

    // "An action on one item. It makes a hold.", "An action on one open hold. It sets the date and time «Released»."
    private Sentence action(Resource action) {
        var makes = resources(action, CREATES).stream().map(node -> "makes " + one(node.getPropertyResourceValue(CLASS)));
        var sets = queries.effect(action).stream().flatMap(effect -> effect.added().entrySet().stream())
                .filter(added -> Queries.isVariable(added.getKey(), "this")).flatMap(added -> added.getValue().stream())
                .map(fact -> "sets " + value(fact.first()));
        var does = Stream.concat(makes, sets).toList();
        return new Sentence("An action" + (action.hasProperty(TARGET) ? " on one " + target(action, TARGET, UnaryOperator.identity()) : "") + "."
                + (does.isEmpty() ? "" : " It " + series(does, "and") + ".")
                + (action.hasProperty(LATER_RELEASE) ? " It is for a later release." : ""), reads(action, TARGET, IN_STATE, CREATES, EFFECT), Sentence.sources(action));
    }

    // "hold", or "open hold" if the part is for one state.
    private String target(Resource part, Property entity, UnaryOperator<String> form) {
        return resource(part, IN_STATE).map(state -> link(state, form.apply(names.inState(state))))
                .orElseGet(() -> link(part.getPropertyResourceValue(entity), form.apply(names.noun(part.getPropertyResourceValue(entity)))));
    }

    private String noun(Resource entity) {
        return link(entity, names.noun(entity));
    }

    // "an item", with a link from the noun.
    private String one(Resource entity) {
        var noun = names.noun(entity);
        return article(noun).substring(0, article(noun).length() - noun.length()) + noun(entity);
    }

    // To the definition of another term.
    private static String link(Resource part, String text) {
        return "<a href=\"#" + place(part.getLocalName()) + "\">" + text + "</a>";
    }

    // The place of a definition on the page.
    static String place(String name) {
        return "g-" + name;
    }

    private static List<Statement> reads(Resource part, Property... terms) {
        return Stream.of(terms).flatMap(term -> statements(part, term).stream()).toList();
    }
}

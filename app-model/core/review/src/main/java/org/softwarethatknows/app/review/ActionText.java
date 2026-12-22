package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.article;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Names.quoted;
import static org.softwarethatknows.app.review.Sentence.notYet;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.apache.jena.graph.Node;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;

// An action as sentences: who may do it and on what, what must be true, what it changes, the message, and
// the rules that it can break.
final class ActionText {

    private final Names names;
    private final Queries queries;
    private final ViewText views;
    private final RuleText rules;
    private final PageText pages;

    ActionText(Names names, Queries queries, ViewText views, RuleText rules, PageText pages) {
        this.names = names;
        this.queries = queries;
        this.views = views;
        this.rules = rules;
        this.pages = pages;
    }

    // used: takes the properties that the sentences name, for each entity.
    List<Sentence> sentences(Resource action, Function<Resource, Set<Resource>> used) {
        var sentences = new ArrayList<Sentence>();
        var actors = resources(action, ACTOR);
        if (action.hasProperty(LATER_RELEASE)) return List.of(PageText.later(action));
        sentences.add(views.actors(action, "do the action"));
        resource(action, TARGET).ifPresent(target -> {
            var one = names.noun(target);
            var state = resource(action, IN_STATE);
            sentences.add(new Sentence("The action is for one " + one + state.map(s -> " in the state " + quoted(label(s))).orElse("") + ".",
                    Stream.of(TARGET, IN_STATE).flatMap(term -> statements(action, term).stream()).toList()));
            state.ifPresent(s -> sentences.add(rules.state(s, one, used.apply(target))));
            if (names.signIn()) for (var role : actors) {
                var access = views.access(target, role, "An account with the role " + quoted(label(role)) + " can do the action for ");
                sentences.add(new Sentence(access.html().replaceFirst(" for only the ", " only for the "), access.reads()));
            }
        });
        for (var statement : statements(action, PRECONDITION)) sentences.add(precondition(statement));
        if (action.hasProperty(INPUT)) sentences.addAll(pages.form(action, used));
        sentences.addAll(effect(action, used));
        for (var statement : statements(action, CONFIRMATION)) {
            var node = statement.getResource();
            sentences.add(new Sentence("After the change, the application shows the message “"
                    + rules.message(label(node), queries.query(node, SH_SELECT)), List.of(statement)));
        }
        sentences.addAll(pages.after(action));
        for (var invariant : rules.thatCanBreak(action)) sentences.add(rules.rule(invariant, "the"));
        return sentences;
    }

    private Sentence precondition(Statement statement) {
        var condition = statement.getResource();
        return new Sentence(queries.ask(condition).filter(facts -> facts.size() == 1).flatMap(facts -> ofTheAccount(facts.getFirst()))
                .map(who -> "There must be " + article(who) + ". If not, the application gives an error.")
                .orElseGet(() -> "This condition must be true: " + notYet(condition, SH_ASK) + "."), List.of(statement));
    }

    // "holder whose «Account» is this account", for ?x <property> $account.
    private Optional<String> ofTheAccount(Queries.Fact fact) {
        if (!fact.subject().isVariable() || Queries.isVariable(fact.subject(), "this") || !Queries.isVariable(fact.object(), "account")
                || fact.path().size() != 1) return Optional.empty();
        return names.entityOf(fact.first()).map(entity -> names.noun(entity) + " whose " + names.quoted(fact.first()) + " is this account");
    }

    // What the action changes: a new resource with its values, or new values of its target.
    private List<Sentence> effect(Resource action, Function<Resource, Set<Resource>> used) {
        var statement = action.getProperty(EFFECT);
        if (statement == null) return List.of();
        var unwritten = List.of(new Sentence("The action makes this change: " + notYet(action, EFFECT) + ".", List.of(statement)));
        var effect = queries.effect(action).filter(e -> e.where().onlyFacts()).orElse(null);
        if (effect == null) return unwritten;
        var target = action.getPropertyResourceValue(TARGET);
        var sentences = new ArrayList<Sentence>();
        for (var entry : effect.added().entrySet()) {
            var subject = entry.getKey();
            var creates = statements(action, CREATES).stream()
                    .filter(s -> Queries.isVariable(subject, string(s.getResource(), VARIABLE))).findFirst();
            var entity = creates.map(s -> s.getResource().getPropertyResourceValue(CLASS))
                    .orElse(Queries.isVariable(subject, "this") ? target : null);
            if (entity == null) return unwritten;
            var values = new ArrayList<String>();
            var entered = new ArrayList<String>();
            for (var fact : entry.getValue()) {
                if (Queries.isType(fact)) continue;
                if (creates.isPresent() && isInput(fact, action)) {
                    entered.add(names.quoted(fact.first()));
                    used.apply(entity).add(fact.first());
                    continue;
                }
                var value = value(fact.object(), target, effect.where());
                if (value.isEmpty()) return unwritten;
                used.apply(entity).add(fact.first());
                var name = names.quoted(fact.first());
                values.add(creates.isPresent() ? "its " + name + " is " + value.get()
                        : "the " + name + " of the " + names.noun(entity) + " to " + value.get());
            }
            if (!entered.isEmpty()) values.addFirst("its " + series(entered, "and") + (entered.size() == 1 ? " is the entered value" : " are the entered values"));
            sentences.add(new Sentence(creates.isPresent() ? "The action makes a new " + names.noun(entity) + ": " + series(values, "and") + "."
                    : "The action sets " + series(values, "and") + ".", Stream.concat(Stream.of(statement), creates.stream()).toList()));
        }
        return sentences;
    }

    // ?new <property> $property: the value that the person enters for the property.
    private static boolean isInput(Queries.Fact fact, Resource action) {
        return Queries.isVariable(fact.object(), fact.first().getLocalName()) && list(action, INPUT).contains(fact.first());
    }

    private Optional<String> value(Node node, Resource target, Queries.Pattern where) {
        if (Queries.isVariable(node, "now")) return Optional.of("the date and the time of the action");
        if (Queries.isVariable(node, "account")) return Optional.of("this account");
        if (Queries.isVariable(node, "this") && target != null) return Optional.of("the " + names.noun(target) + " of the action");
        var facts = where.facts().stream().filter(f -> f.subject().equals(node)).toList();
        return facts.size() == 1 ? ofTheAccount(facts.getFirst()).map(who -> "the " + who) : Optional.empty();
    }
}

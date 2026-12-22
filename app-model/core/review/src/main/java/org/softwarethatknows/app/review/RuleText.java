package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.article;
import static org.softwarethatknows.app.review.English.capital;
import static org.softwarethatknows.app.review.English.lower;
import static org.softwarethatknows.app.review.English.plural;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Html.esc;
import static org.softwarethatknows.app.review.Names.quoted;
import static org.softwarethatknows.app.review.Sentence.notYet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.TextRule;

// The conditions and the rules of a model as text: a state, an invariant, a calculated value, and the
// messages with their values. A form that it does not know, it shows as it is, marked "not yet as text".
final class RuleText {

    private final Model model;
    private final Names names;
    private final Queries queries;

    RuleText(Model model, Names names, Queries queries) {
        this.model = model;
        this.names = names;
        this.queries = queries;
    }

    // "A hold is in the state «Open» if it has no «Released»."
    Sentence state(Resource state, String one, Set<Resource> used) {
        var condition = state.getPropertyResourceValue(CONDITION);
        var absent = queries.stateProperty(state, true);
        var present = queries.stateProperty(state, false);
        absent.or(() -> present).ifPresent(used::add);
        var text = absent.map(p -> "it has no " + names.quoted(p))
                .or(() -> present.map(p -> "it has a value " + names.quoted(p)))
                .orElseGet(() -> "this condition is true: " + notYet(condition, SH_ASK));
        return new Sentence(capital(article(one)) + " is in the state " + quoted(label(state)) + " if " + text + ".",
                List.of(condition.getProperty(SH_ASK)), Sentence.sources(state));
    }

    // The invariants that the action can break: app:Action checks all of them after its effect.
    List<Resource> thatCanBreak(Resource action) {
        return values(model, SH_SPARQL).map(RDFNode::asResource)
                .filter(invariant -> queries.canBreak(action, invariant))
                .sorted(Comparator.comparing(invariant -> string(invariant, SH_MESSAGE)))
                .toList();
    }

    // The rule, and what happens if an action breaks it.
    Sentence rule(Resource invariant, String article) {
        var message = invariant.getProperty(SH_MESSAGE);
        var rule = rule(invariant);
        return new Sentence(rule.html() + " If " + article + " action breaks this rule, it changes nothing, and the application shows the message “"
                + message(message.getString(), queries.query(invariant, SH_SELECT)), List.of(rule.reads().getFirst(), message));
    }

    Sentence rule(Resource invariant) {
        var query = queries.query(invariant, SH_SELECT);
        var entity = subjects(model, SH_SPARQL, invariant).findFirst().orElseThrow().getPropertyResourceValue(SH_TARGET_CLASS);
        var text = query.flatMap(q -> rule(q, entity)).orElseGet(() -> "This query must have no result: " + notYet(invariant, SH_SELECT) + ".");
        return new Sentence(text, List.of(invariant.getProperty(SH_SELECT)));
    }

    // The five forms of an invariant that models use; its query finds what is wrong.
    private Optional<String> rule(Queries.Select query, Resource entity) {
        var pattern = query.pattern();
        if (!pattern.absent().isEmpty() || !pattern.counts().isEmpty() || !pattern.values().isEmpty()) return Optional.empty();
        if (!query.having().isEmpty()) return pattern.filters().isEmpty() ? limit(query) : Optional.empty();
        if (pattern.filters().size() != 1) return Optional.empty();
        return Queries.Comparison.of(pattern.filters().getFirst()).flatMap(comparison -> switch (comparison.operator()) {
            case "!=" -> comparison.value() != null ? always(comparison, pattern.facts(), entity) : pair(comparison, pattern.facts(), entity);
            case "<" -> never(comparison, "less than", "before", pattern.facts(), entity);
            case ">" -> never(comparison, "more than", "after", pattern.facts(), entity);
            default -> Optional.empty();
        });
    }

    // GROUP BY $this HAVING (COUNT(?x) > n)
    private Optional<String> limit(Queries.Select query) {
        return Queries.limit(query.having()).flatMap(limit -> counted(new Queries.Count(limit.getKey(), query.pattern().facts()))
                .map(c -> (limit.getValue() == 1 ? "There is never more than 1 " + c.one()
                        : "There are never more than " + limit.getValue() + " " + c.all()) + " with the same " + names.quoted(c.of()) + "."));
    }

    // ?value < n, ?value < ?other: values of $this.
    private Optional<String> never(Queries.Comparison comparison, String number, String time, List<Queries.Fact> facts, Resource entity) {
        return ofThis(comparison.left(), facts).flatMap(left -> {
            var start = "The " + names.quoted(left) + " of " + article(names.noun(entity)) + " is never ";
            if (comparison.number() != null) return Optional.of(start + number + " " + comparison.number() + ".");
            var words = names.datatype(List.of(left)).startsWith("date") ? time : number;
            return ofThis(comparison.right(), facts).map(right -> start + words + " its " + names.quoted(right) + ".");
        });
    }

    // ?value != <resource>: a value of $this, or of something that $this is linked to.
    private Optional<String> always(Queries.Comparison comparison, List<Queries.Fact> facts, Resource entity) {
        if (facts.size() != 1 || !Queries.isVariable(facts.getFirst().subject(), "this")
                || !Queries.isVariable(facts.getFirst().object(), comparison.left())) return Optional.empty();
        var path = facts.getFirst().path().reversed().stream().map(property -> "the " + names.quoted(property) + " of ").collect(Collectors.joining());
        return Optional.of(capital(path) + article(names.noun(entity)) + " is always "
                + quoted(label(model.getResource(comparison.value().getURI()))) + ".");
    }

    private Optional<Resource> ofThis(String variable, List<Queries.Fact> facts) {
        return facts.stream().filter(f -> Queries.isVariable(f.subject(), "this") && f.path().size() == 1 && Queries.isVariable(f.object(), variable))
                .map(Queries.Fact::first).findFirst();
    }

    // ?other != $this: two with the same values, when the facts of $this are those of the other one too.
    private Optional<String> pair(Queries.Comparison comparison, List<Queries.Fact> facts, Resource entity) {
        var variables = Arrays.asList(comparison.left(), comparison.right());
        if (!variables.contains("this") || variables.contains(null)) return Optional.empty();
        var other = variables.get(variables.indexOf("this") == 0 ? 1 : 0);
        Function<String, Set<List<Object>>> of = name -> facts.stream().filter(f -> Queries.isVariable(f.subject(), name))
                .map(f -> List.<Object>of(f.path(), f.object())).collect(Collectors.toSet());
        if (!of.apply("this").equals(of.apply(other))) return Optional.empty();
        var states = new StringBuilder();
        var same = new ArrayList<String>();
        for (var fact : facts) {
            if (!Queries.isVariable(fact.subject(), "this")) continue;
            if (isState(fact)) states.append(inState(fact));
            else if (fact.path().size() == 1 && fact.object().isVariable()) same.add("the same " + names.quoted(fact.first()));
            else return Optional.empty();
        }
        return same.isEmpty() ? Optional.empty()
                : Optional.of("Two " + plural(names.noun(entity)) + states + " never have " + series(same, "and") + ".");
    }

    private static boolean isState(Queries.Fact fact) {
        return fact.first().equals(IN) && fact.object().isURI();
    }

    private String inState(Queries.Fact fact) {
        return " in the state " + quoted(label(model.getResource(fact.object().getURI())));
    }

    // What is counted: "holds in the state «Open»", as a term "open holds", and the property that links each to $this.
    private record Counted(String one, String all, String terms, Resource of) {}

    private Optional<Counted> counted(Queries.Count count) {
        Resource link = null;
        var states = new StringBuilder();
        var terms = new StringBuilder();
        for (var fact : count.facts()) {
            if (!Queries.isVariable(fact.subject(), count.variable())) return Optional.empty();
            if (isState(fact)) {
                states.append(inState(fact));
                terms.append(lower(label(model.getResource(fact.object().getURI())))).append(" ");
            } else if (link == null && fact.path().size() == 1 && Queries.isVariable(fact.object(), "this")) link = fact.first();
            else return Optional.empty();
        }
        var of = link;
        return Optional.ofNullable(of).flatMap(names::entityOf).map(names::noun)
                .map(noun -> new Counted(noun + states, plural(noun) + states, terms + plural(noun), of));
    }

    // The rule that calculates a property: a value of the entity minus a number.
    private record Calculation(Resource total, Counted counted, Statement rule) {}

    private Optional<Calculation> calculation(Resource property) {
        return values(model, SH_RULE).map(RDFNode::asResource)
                .flatMap(rule -> queries.difference(rule).stream().filter(d -> d.derived().equals(property))
                        .flatMap(d -> counted(d.count()).stream().map(c -> new Calculation(d.total(), c, rule.getProperty(SH_CONSTRUCT)))))
                .findFirst();
    }

    // "«Free» is «Units» minus the number of holds in the state «Open» whose «Item» is this item."
    Optional<Sentence> calculation(Resource entity, Resource property) {
        return calculation(property).map(c -> new Sentence(
                names.quoted(property) + " is " + names.quoted(c.total()) + " minus the number of " + c.counted().all()
                        + " whose " + names.quoted(c.counted().of()) + " is this " + names.noun(entity) + ".",
                List.of(c.rule()), Sentence.sources(property))).or(() -> joined(property, names.quoted(property) + " is this text: "));
    }

    // "«Name» is «First name» and «Last name», with a space between them."
    private Optional<Sentence> joined(Resource property, String start) {
        return values(model, SH_RULE).map(RDFNode::asResource).flatMap(rule -> TextRule.of(model, string(rule, SH_CONSTRUCT)).stream()
                .filter(text -> text.derived().equals(property)).map(text -> new Sentence(start
                        + text.parts().stream().map(part -> part.property().map(names::quoted).orElse(part.text().equals(" ") ? "a space" : "“" + esc(part.text()) + "”"))
                                .collect(Collectors.joining(", ")) + ".", List.of(rule.getProperty(SH_CONSTRUCT)), Sentence.sources(property)))).findFirst();
    }

    // "The «Units» of an item minus the number of open holds of that item."; with another name for the link,
    // "... of open holds whose «Thing» is that item."
    Optional<Sentence> definition(Resource property) {
        return names.entityOf(property).map(names::noun).flatMap(noun -> calculation(property).map(c -> new Sentence(
                "The " + names.quoted(c.total()) + " of " + article(noun) + " minus the number of " + c.counted().terms()
                        + (noun.equalsIgnoreCase(Rdf.propertyName(model, c.counted().of())) ? " of" : " whose " + names.quoted(c.counted().of()) + " is")
                        + " that " + noun + ".",
                List.of(c.rule()), Sentence.sources(property)))).or(() -> joined(property, "This text: "));
    }

    // The end of a sentence: a message with {?name} for a value, which becomes the name of the property
    // that gives the value.
    String message(String text, Optional<Queries.Select> query) {
        var result = esc(text);
        for (var fact : query.map(q -> q.pattern().facts()).orElse(List.of()))
            if (fact.object().isVariable())
                result = result.replace("{?" + fact.object().getName() + "}", quoted(names.path(fact.path())));
        return result + (result.endsWith(".") ? "”" : "”.");
    }
}

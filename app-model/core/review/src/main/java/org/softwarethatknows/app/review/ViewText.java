package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.steps;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.capital;
import static org.softwarethatknows.app.review.English.direction;
import static org.softwarethatknows.app.review.English.lower;
import static org.softwarethatknows.app.review.English.plural;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Html.esc;
import static org.softwarethatknows.app.review.Names.quoted;
import static org.softwarethatknows.app.review.Sentence.notYet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.softwarethatknows.app.core.Rdf;

// A view as sentences: who may open it, its rows, columns, search and order, and the actions it offers.
final class ViewText {

    private final Model model;
    private final Names names;
    private final Queries queries;
    private final RuleText rules;

    ViewText(Model model, Names names, Queries queries, RuleText rules) {
        this.model = model;
        this.names = names;
        this.queries = queries;
        this.rules = rules;
    }

    // used: takes the properties of the entity that the sentences name.
    List<Sentence> sentences(Resource view, Set<Resource> used) {
        var entity = view.getPropertyResourceValue(SHOWS);
        var one = names.noun(entity);
        var all = plural(one);
        var actors = resources(view, ACTOR);
        var sentences = new ArrayList<Sentence>();

        sentences.add(actors(view, "open the view"));
        if (names.signIn()) for (var role : actors)
            sentences.add(access(entity, role, "For an account with the role " + quoted(label(role)) + ", the view shows "));
        for (var state : statements(view, IN_STATE)) {
            sentences.add(new Sentence("The view shows only the " + all + " in the state " + quoted(label(state.getResource())) + ".",
                    List.of(state)));
            sentences.add(rules.state(state.getResource(), one, used));
        }
        sentences.add(columns(view, one, used));
        if (view.hasProperty(SEARCH_ON)) sentences.addAll(search(view, all, used));
        sentences.addAll(order(view, used, "view", "the rows"));
        sentences.addAll(emptyTexts(view, one, all));

        for (var offer : statements(view, ROW_ACTION))
            sentences.add(new Sentence("On each row, the view offers the action " + quoted(label(offer.getResource())) + " for the " + one
                    + " of the row" + (names.signIn() ? ", but only to an account with the role " + doers(offer.getResource(), actors) : "") + ".", List.of(offer)));
        for (var offer : statements(view, VIEW_ACTION))
            sentences.add(new Sentence("The view offers the action " + quoted(label(offer.getResource()))
                    + ", which is not for one row" + (names.signIn() ? ", only to an account with the role " + doers(offer.getResource(), actors) : "") + ".", List.of(offer)));
        for (var opens : statements(view, OPENS))
            sentences.add(new Sentence("When a person clicks a row, the page " + quoted(label(opens.getResource())) + " of the " + one + " opens.", List.of(opens)));
        for (var only : statements(view, ONLY_MATCH_OPENS))
            sentences.add(new Sentence("If a search finds only one " + one + ", that page opens immediately, without the list.", List.of(only)));
        return sentences;
    }

    // Who can use a part. Without sign-in the application does not check it.
    Sentence actors(Resource part, String use) {
        var roles = names.roles(resources(part, ACTOR));
        var what = use + " " + quoted(label(part));
        return new Sentence(names.signIn() ? "Only a signed-in account with the role " + roles + " can " + what + "."
                : "Each person who uses the application can " + what + ", without a sign-in. It is for the role " + roles + ".", statements(part, ACTOR));
    }

    private String doers(Resource action, List<Resource> actors) {
        return names.roles(resources(action, ACTOR).stream().filter(actors::contains).toList());
    }

    // Which rows a role may read: app:readableBy of the entity. The rows come after the given words.
    Sentence access(Resource entity, Resource role, String who) {
        var all = plural(names.noun(entity));
        var access = subjects(model, SH_TARGET_CLASS, entity).flatMap(shape -> resources(shape, READABLE_BY).stream())
                .filter(rule -> role.equals(rule.getPropertyResourceValue(ROLE))).toList();
        var reads = access.stream().flatMap(rule -> statements(rule).stream()).toList();
        if (access.isEmpty()) return new Sentence(who + "no " + all + ".", reads);
        if (access.stream().anyMatch(rule -> !rule.hasProperty(WHEN))) return new Sentence(who + "all the " + all + ".", reads);
        var condition = access.getFirst().getPropertyResourceValue(WHEN);
        var text = access.size() > 1 ? Optional.<String>empty() : queries.ask(condition).filter(facts -> facts.size() == 1)
                .map(List::getFirst)
                .filter(fact -> Queries.isVariable(fact.subject(), "this") && Queries.isVariable(fact.object(), "account"))
                .map(fact -> "the " + esc(lower(names.path(fact.path()))) + " is this account");
        return new Sentence(who + "only the " + all + " for which "
                + text.orElseGet(() -> "this condition is true: " + notYet(condition, SH_ASK)) + ".", reads);
    }

    private Sentence columns(Resource view, String one, Set<Resource> used) {
        return new Sentence("Each row of the view shows one " + one + ". The row shows these values, in this sequence: " + columnNames(view, used) + ".",
                columnReads(view));
    }

    String columnNames(Resource part, Set<Resource> used) {
        return series(list(part, COLUMN).stream().map(column -> column(column.asResource(), used)).toList(), "and");
    }

    List<Statement> columnReads(Resource part) {
        var reads = new ArrayList<>(statements(part, COLUMN));
        for (var column : list(part, COLUMN)) {
            reads.add(column.asResource().getProperty(SH_PATH));
            reads.addAll(statements(column.asResource(), JOINED_BY));
        }
        return reads;
    }

    // A column: its name, and, for a path through other entities, what the value is.
    private String column(Resource column, Set<Resource> used) {
        if (column.hasProperty(JOINED_BY)) return joined(column);
        var path = path(column, used);
        var name = quoted(text(column, SH_NAME).orElse(path));
        return steps(column.getProperty(SH_PATH).getObject()).size() == 1 ? name : name + " (" + esc(path) + ")";
    }

    // A column with a value of each row that links to this row.
    private String joined(Resource column) {
        var path = list(column, SH_PATH);
        var link = Rdf.inverse(path.getFirst()).orElseThrow();
        var value = names.quoted(path.getLast().asResource());
        var between = string(column, JOINED_BY);
        return quoted(text(column, SH_NAME).orElseThrow()) + " (the " + value + " of each " + names.noun(names.entityOf(link).orElseThrow()) + " whose " + names.quoted(link)
                + " is the row, in alphabetical sequence, with " + (between.isBlank() ? "a space" : "“" + esc(between) + "”") + " between them)";
    }

    // The name of the path of a column or of a sort key.
    private String path(Resource node, Set<Resource> used) {
        return path(node.getProperty(SH_PATH).getObject(), used);
    }

    private String path(RDFNode path, Set<Resource> used) {
        var steps = steps(path);
        if (steps.size() == 1) used.add(steps.getFirst());
        return names.path(steps);
    }

    private List<Sentence> search(Resource view, String all, Set<Resource> used) {
        var reads = Stream.of(SEARCH_ON, SEARCH_MATCH, SEARCH_LABEL, SEARCH_TEXT).flatMap(term -> statements(view, term).stream()).toList();
        var searched = list(view, SEARCH_ON).stream().map(path -> "the " + lower(path(path, used))).toList();
        var field = "The user can enter a search text" + text(view, SEARCH_LABEL).map(name -> " in the field " + quoted(name)).orElse("")
                + text(view, SEARCH_TEXT).map(button -> ", and starts the search with the button " + quoted(button)).orElse("") + ".";
        var found = "the view shows only the " + all + " for which " + series(searched, "or")
                + (view.hasProperty(SEARCH_MATCH, STARTS_WITH) ? " starts with" : " contains") + " the search text.";
        return List.of(
                new Sentence(field + " The view ignores the spaces at the start and at the end of the search text.", reads, List.of(), because(reads, field, SEARCH_LABEL, SEARCH_TEXT)),
                new Sentence("If the search text is then empty, the view shows all the " + all + seen() + ".", reads),
                new Sentence("If not, " + found + " For this comparison, an upper-case letter and its lower-case letter are equal.", reads, List.of(), because(reads, capital(found), SEARCH_ON, SEARCH_MATCH)));
    }

    // The text that the statements with these terms lead to.
    private static Map<Statement, String> because(List<Statement> reads, String text, Property... terms) {
        return reads.stream().filter(read -> List.of(terms).contains(read.getPredicate())).collect(Collectors.toMap(read -> read, read -> text));
    }

    private String seen() {
        return names.signIn() ? " that the account can see" : "";
    }

    // place: the view or the page.
    List<Sentence> order(Resource view, Set<Resource> used, String place, String rows) {
        var keys = list(view, ORDER_BY).stream().map(RDFNode::asResource).toList();
        if (keys.isEmpty()) return List.of(new Sentence("The sequence of " + rows + " is not specified.", List.of()));
        var sentences = new ArrayList<Sentence>();
        var before = new ArrayList<String>();
        var caseless = new ArrayList<String>();
        var caselessReads = new ArrayList<Statement>();
        var texts = false;
        for (var key : keys) {
            var path = key.getProperty(SH_PATH);
            if (path.getObject().equals(RECORDED)) {
                sentences.add(new Sentence((before.isEmpty() ? "The " + place + " shows " + rows : "If two or more have the same " + series(before, "and") + ", the " + place + " shows them")
                        + " in the sequence in which they were stored.", List.of(path)));
                continue;
            }
            var name = quoted(path(key, used));
            var datatype = names.datatype(steps(path.getObject()));
            var by = name + ", " + direction(datatype, key.hasLiteral(DESCENDING, true)) + ".";
            sentences.add(new Sentence(before.isEmpty() ? "The " + place + " sorts " + rows + " by " + by
                    : "If two or more rows have the same " + series(before, "and") + ", the " + place + " sorts them by " + by, List.of(path)));
            before.add(name);
            texts |= datatype.equals("string");
            if (key.hasLiteral(IGNORE_CASE, true)) {
                caseless.add(name);
                caselessReads.add(key.getProperty(IGNORE_CASE));
            }
        }
        if (!caseless.isEmpty())
            sentences.add(new Sentence("For " + series(caseless, "and") + ", the " + place + " does not compare upper-case and lower-case letters: "
                    + "two texts that are different only in upper-case and lower-case letters are the same.", caselessReads));
        if (texts) sentences.add(collation(place));
        return sentences;
    }

    // The rule for the order of texts, from the vocabulary's meaning of app:collation.
    private Sentence collation(String place) {
        var statements = subjects(model, COLLATION, null).flatMap(ontology -> statements(ontology, COLLATION).stream()).toList();
        if (statements.isEmpty()) return new Sentence("The " + place + " compares texts by the numbers of their Unicode characters.", List.of());
        var collation = statements.getFirst().getResource();
        return new Sentence(collation.equals(UNICODE_ROOT)
                ? "The " + place + " compares texts by the Unicode root collation (CLDR root, ICU locale “und”): first it compares the letters "
                        + "without their accents, then the accents, then upper-case and lower-case letters. Thus “Ö” comes between “O” and “P”."
                : notYet("the collation " + esc(collation.getURI())), statements);
    }

    private List<Sentence> emptyTexts(Resource view, String one, String all) {
        var empty = statements(view, EMPTY_TEXT);
        var sentence = new Sentence((names.signIn() ? "If the account can see no " : "If there is no ") + one + ", the view shows the text “" + esc(string(view, EMPTY_TEXT))
                + "” instead of the rows.", empty);
        if (!view.hasProperty(SEARCH_ON)) return List.of(sentence);
        var noMatch = view.hasProperty(NO_MATCH_TEXT) ? NO_MATCH_TEXT : EMPTY_TEXT;
        return List.of(sentence, new Sentence((names.signIn() ? "If the account can see one or more " : "If there are one or more ") + all + ", but no " + one
                + " agrees with the search text, the view shows the text “" + esc(string(view, noMatch)) + "” instead of the rows.",
                statements(view, noMatch)));
    }
}

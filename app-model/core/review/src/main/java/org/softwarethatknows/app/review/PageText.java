package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.ofShape;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.capital;
import static org.softwarethatknows.app.review.English.plural;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Html.esc;
import static org.softwarethatknows.app.review.Names.quoted;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

// The page of one row as sentences: its values, the rows that belong to it, and the actions it offers. And
// the form of an action: what it shows, what a person enters, and what happens then.
//
// used: takes the properties that the sentences name, for each entity.
final class PageText {

    private final Names names;
    private final ViewText views;
    private final RuleText rules;

    PageText(Names names, ViewText views, RuleText rules) {
        this.names = names;
        this.views = views;
        this.rules = rules;
    }

    List<Sentence> details(Resource details, Function<Resource, Set<Resource>> used) {
        var entity = details.getPropertyResourceValue(SHOWS);
        var one = names.noun(entity);
        var sentences = new ArrayList<Sentence>();
        sentences.add(views.actors(details, "open the page"));
        sentences.add(new Sentence("The page shows one " + one + ", with these values, in this sequence: " + views.columnNames(details, used.apply(entity)) + ".",
                views.columnReads(details)));
        sentences.addAll(notFound(entity));
        sentences.addAll(parts(details, one, "page", "The page", used));
        for (var offer : statements(details, VIEW_ACTION))
            sentences.add(new Sentence("The page offers the action " + quoted(label(offer.getResource())) + " for the " + one + ".", List.of(offer)));
        return sentences;
    }

    // The rows that belong to a row, and the rows that belong to those.
    private List<Sentence> parts(Resource above, String of, String place, String start, Function<Resource, Set<Resource>> used) {
        var sentences = new ArrayList<Sentence>();
        for (var node : list(above, PART)) {
            var part = node.asResource();
            var through = part.getPropertyResourceValue(THROUGH);
            var entity = names.entityOf(through).orElseThrow();
            var one = names.noun(entity);
            var all = plural(one);
            used.apply(entity).add(through);
            var reads = new ArrayList<>(views.columnReads(part));
            reads.addAll(statements(part, THROUGH));
            reads.addAll(statements(part, RDFS.label));
            sentences.add(new Sentence(start + " shows the " + all + " whose " + names.quoted(through) + " is this " + of
                    + text(part, RDFS.label).map(label -> ", under the title " + quoted(label)).orElse("") + ". For each " + one
                    + ", it shows these values, in this sequence: " + views.columnNames(part, used.apply(entity)) + ".", reads));
            sentences.addAll(views.order(part, used.apply(entity), place, "the " + all));
            for (var empty : statements(part, EMPTY_TEXT))
                sentences.add(new Sentence("If there is no such " + one + ", it shows the text “" + esc(empty.getString()) + "”.", List.of(empty)));
            for (var offer : statements(part, ROW_ACTION))
                sentences.add(new Sentence("For each " + one + ", the " + place + " offers the action " + quoted(label(offer.getResource())) + ".", List.of(offer)));
            sentences.addAll(parts(part, one, place, "For each " + one + ", the " + place, used));
        }
        return sentences;
    }

    private List<Sentence> notFound(Resource entity) {
        return statements(entity, NOT_FOUND_TEXT).stream().map(text -> new Sentence("If the " + names.noun(entity)
                + " does not exist, the application shows the text “" + esc(text.getString()) + "”.", List.of(text))).toList();
    }

    // The form before the action: for whom, what it shows, what a person enters, and a refusal.
    List<Sentence> form(Resource action, Function<Resource, Set<Resource>> used) {
        var sentences = new ArrayList<Sentence>();
        var target = resource(action, TARGET);
        for (var under : statements(action, UNDER)) {
            var above = ofShape(action.getModel(), under.getResource(), SH_CLASS).orElseThrow().asResource();
            var one = names.noun(target.orElseThrow());
            sentences.add(new Sentence("The address of the form names the " + one + " and the " + names.noun(above) + ". If the " + names.quoted(under.getResource())
                    + " of the " + one + " is another " + names.noun(above) + ", the application answers as if the " + one + " does not exist.", List.of(under)));
            sentences.addAll(notFound(above));
        }
        target.ifPresent(row -> {
            sentences.addAll(notFound(row));
            if (action.hasProperty(COLUMN))
                sentences.add(new Sentence("The form shows this value of the " + names.noun(row) + ": " + views.columnNames(action, used.apply(row)) + ".", views.columnReads(action)));
            sentences.addAll(parts(action, names.noun(row), "form", "The form", used));
        });
        sentences.add(new Sentence("The person enters these values, in this sequence: " + series(list(action, INPUT).stream()
                .map(input -> names.quoted(input.asResource())).toList(), "and") + ".", statements(action, INPUT)));
        for (var submit : statements(action, SUBMIT_TEXT))
            sentences.add(new Sentence("The button of the form has the text " + quoted(submit.getString()) + ".", List.of(submit)));
        sentences.add(new Sentence("If a value does not agree with its rules, the action changes nothing. The message of the rule is at the value, and the values stay in the form.",
                statements(action, INPUT)));
        for (var refused : statements(action, REFUSED_TEXT))
            sentences.add(new Sentence("Then the application also shows the message “" + rules.message(refused.getString(), Optional.empty()), List.of(refused)));
        return sentences;
    }

    // A role in an application without sign-in.
    static Sentence role(Resource role) {
        return new Sentence(quoted(label(role)) + " is the role of the persons that the parts of the application are for. There is no sign-in: the application does not check the role.",
                statements(role), Sentence.sources(role));
    }

    // The pages after the form.
    List<Sentence> after(Resource action) {
        return Stream.concat(page(action, NEXT, "After the action, the application opens "),
                page(action, CANCEL, "If the person cancels, nothing changes, and the application opens ")).toList();
    }

    private Stream<Sentence> page(Resource action, Property term, String start) {
        return statements(action, term).stream().map(page -> {
            var isDetails = page.getResource().hasProperty(RDF.type, DETAILS);
            return new Sentence(start + (isDetails ? "the page " : "the view ") + quoted(label(page.getResource()))
                    + (isDetails ? " of the " + names.noun(page.getResource().getPropertyResourceValue(SHOWS)) : "") + ".", List.of(page));
        });
    }

    // An action that this release only offers.
    static Sentence later(Resource action) {
        return new Sentence(capital("this release only offers the action ") + quoted(label(action)) + ": " + esc(string(action, LATER_RELEASE)),
                statements(action, LATER_RELEASE), resources(action, WAS_DERIVED_FROM));
    }
}

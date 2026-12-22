package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.integer;
import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.article;
import static org.softwarethatknows.app.review.English.count;
import static org.softwarethatknows.app.review.English.plural;
import static org.softwarethatknows.app.review.English.range;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Html.esc;
import static org.softwarethatknows.app.review.Names.quoted;
import static org.softwarethatknows.app.review.Sentence.notYet;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;

// The values of an entity as sentences, one for each property, from the shapes of the property.
final class ValueText {

    // The terms of a property shape that a sentence writes, or that need no text.
    private static final Set<Property> WRITTEN = Set.of(SH_PATH, SH_NAME, SH_ORDER, SH_MESSAGE, SH_MIN_COUNT, SH_MAX_COUNT, SH_DATATYPE,
            SH_CLASS, SH_IN, SH_PATTERN, UNIQUE, SH_MIN_LENGTH, SH_MAX_LENGTH, SH_MIN_INCLUSIVE, SH_MAX_INCLUSIVE,
            SH_DESCRIPTION);

    private final Names names;
    private final RuleText rules;

    ValueText(Names names, RuleText rules) {
        this.names = names;
        this.rules = rules;
    }

    Sentence sentence(Resource entity, Resource property) {
        var one = names.noun(entity);
        var name = names.quoted(property);
        var text = new ArrayList<Part>();
        var reads = new ArrayList<Statement>();
        List<Resource> extra = List.of();
        // The shape with a datatype first, a uniqueness shape after it.
        var shapes = names.shapes(property).stream().filter(shape -> names.owner(shape).filter(entity::equals).isPresent())
                .sorted(Comparator.comparing(shape -> shape.hasProperty(UNIQUE))).toList();
        var named = shapes.stream().flatMap(shape -> part("", shape, SH_MIN_COUNT, SH_MAX_COUNT, SH_NAME, SH_PATH, SH_CLASS).from().stream()).toList();
        if (shapes.stream().noneMatch(s -> s.hasProperty(SH_MIN_COUNT) || s.hasProperty(SH_MAX_COUNT)))
            text.add(new Part(count(one, name, 0, Optional.empty()), named));
        for (var shape : shapes) {
            text.addAll(texts(shape, property, one));
            statements(shape).stream().filter(s -> !s.getPredicate().equals(WAS_DERIVED_FROM)).forEach(reads::add);
        }
        if (property.hasProperty(RDF.type, DERIVED)) {
            var calculation = rules.calculation(entity, property)
                    .orElseGet(() -> new Sentence(notYet("a rule calculates " + name + "."), List.of()));
            text.add(new Part(calculation.html(), calculation.reads()));
            reads.addAll(calculation.reads());
            extra = calculation.extra();
        }
        var because = new HashMap<Statement, String>();
        text.forEach(part -> part.from().forEach(statement -> because.put(statement, part.text())));
        return new Sentence(text.stream().map(Part::text).collect(Collectors.joining(" ")), reads, extra, because);
    }

    private List<Part> texts(Resource shape, Resource property, String one) {
        var name = names.quoted(property);
        var texts = new ArrayList<Part>();
        if (shape.hasProperty(SH_MIN_COUNT) || shape.hasProperty(SH_MAX_COUNT))
            texts.add(part(count(one, name, integer(shape, SH_MIN_COUNT).orElse(0), integer(shape, SH_MAX_COUNT)), shape, SH_MIN_COUNT, SH_MAX_COUNT, SH_NAME, SH_PATH, SH_CLASS));
        resource(shape, SH_DATATYPE).ifPresent(type -> texts.add(part(name + kind(type.getURI(), shape) + ".", shape, SH_DATATYPE, SH_MIN_LENGTH, SH_MAX_LENGTH, SH_MIN_INCLUSIVE, SH_MAX_INCLUSIVE)));
        // The kind of thing, when the name of the property does not say it.
        resource(shape, SH_CLASS).map(names::noun).filter(kind -> !name.equalsIgnoreCase(quoted(kind)))
                .ifPresent(kind -> texts.add(part(name + " is " + article(kind) + ".", shape, SH_CLASS)));
        if (shape.hasProperty(SH_IN))
            texts.add(part(name + " is " + series(list(shape, SH_IN).stream().map(value -> value.isLiteral()
                    ? "“" + esc(value.asLiteral().getLexicalForm()) + "”" : quoted(label(value.asResource()))).toList(), "or") + ".", shape, SH_IN));
        statements(shape).stream().map(Statement::getPredicate)
                .filter(term -> List.of(APP, SH).contains(term.getNameSpace()) && !WRITTEN.contains(term)).distinct()
                .forEach(term -> texts.add(part(notYet("<code>" + term.getLocalName() + "</code> of " + name), shape, term)));
        text(shape, SH_PATTERN).ifPresent(p -> texts.add(part(name + " agrees with the regular expression <code>" + esc(p) + "</code>.", shape, SH_PATTERN)));
        if (shape.hasLiteral(UNIQUE, true))
            texts.add(part("No two " + plural(one) + " have the same " + name + "." + text(shape, SH_MESSAGE)
                    .map(message -> " If a change gives two " + plural(one) + " the same " + name
                            + ", the change is refused with the message “" + esc(message.replaceFirst("\\.$", "")) + ".”").orElse(""), shape, UNIQUE, SH_MESSAGE));
        return texts;
    }

    // A part of the sentence, and the statements that lead to it.
    private record Part(String text, List<Statement> from) {}

    private static Part part(String text, Resource subject, Property... terms) {
        return new Part(text, Stream.of(terms).flatMap(term -> statements(subject, term).stream()).toList());
    }

    private static String kind(String datatype, Resource shape) {
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> " is a text" + range(text(shape, SH_MIN_LENGTH), text(shape, SH_MAX_LENGTH), " characters");
            case "integer" -> " is a whole number" + range(text(shape, SH_MIN_INCLUSIVE), text(shape, SH_MAX_INCLUSIVE), "");
            case "decimal" -> " is a number" + range(text(shape, SH_MIN_INCLUSIVE), text(shape, SH_MAX_INCLUSIVE), "");
            case "boolean" -> " is yes or no";
            case "date" -> " is a date";
            case "dateTime" -> " is a date and a time of day, without a time zone";
            default -> " has the datatype <code>" + esc(datatype) + "</code>";
        };
    }
}

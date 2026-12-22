package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.integer;
import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.statements;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.plural;
import static org.softwarethatknows.app.review.English.capital;
import static org.softwarethatknows.app.review.English.article;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Html.esc;
import static org.softwarethatknows.app.review.Names.quoted;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.review.GlossaryTable.Cell;

// The view that compares the model with the original documents: for each requirement the original documents or the model on the left, the
// generated text on the right, and at the end what a reviewer still has to decide or to repair.
final class Comparison {

    private static final String LEGEND = """
            <p><b>Start here.</b> The review has two steps: compare the two specs in this view, then confirm each requirement and each decision
            in <a href="#acceptance">Acceptance</a>. The <a href="#glossaries">Glossaries</a> are only for looking up a term.</p>
            <p>Each requirement is here two times: first as the original spec (or as the part of the knowledge model that comes from it), then as the
            spec that is generated from the knowledge model only. If both have the same meaning, the extraction is correct. A meaning
            that is different, missing or added shows an error in the knowledge model, a decision that needs a confirmation, or a change that people
            made in the knowledge model after the extraction.</p>
            <details class="legend"><summary>Legend: how the two sides are linked</summary><table>
            <tr><th>Mark</th><th>Meaning</th></tr>
            <tr><td><span class="lit">Yellow</span></td><td>A sentence and its sources. Pointing at one side shows the other side; a click keeps the marks, and Esc or
            a second click removes them.</td></tr>
            <tr><td><span class="cited">Thin underline</span></td><td>A passage of the original spec that a generated sentence uses.</td></tr>
            <tr><td><span class="uncited">Pale</span></td><td>A passage that no generated sentence uses: the knowledge model possibly does not have this information.</td></tr>
            <tr><td><span class="nosrc">Dotted red line</span></td><td>A generated sentence without a source: the knowledge model possibly adds this information.</td></tr>
            <tr><td><span class="status" data-state="open">State</span></td><td>The state of the requirement, or of a decision that the sentence comes from, in the acceptance.
            If the decision is not confirmed, the sentence has no confirmed basis.</td></tr>
            <tr><td><span class="modeling-term">Dotted line</span></td><td>In the view “Knowledge knowledge model as spec”: a term of the modeling glossary (in the view “Glossaries”). Pointing at it shows what the application
            does because of it; a click on the statement shows this for all its terms.</td></tr>
            <tr><td><span class="open">Orange</span></td><td>A part of the knowledge model that the generator cannot yet write as text.</td></tr>
            </table></details>
            """;

    private final Model model;
    private final Names names;
    private final ViewText views;
    private final PageText pages;
    private final ActionText actions;
    private final RuleText rules;
    private final ValueText values;
    private final Turtle turtle;
    private final Glossary glossary;

    // The requirement that each view and action is under. A later requirement links to it, and shows only
    // what comes from itself.
    private final Map<Resource, Resource> shown = new LinkedHashMap<>();
    private final Set<List<Resource>> shownValues = new LinkedHashSet<>();
    private final Set<Resource> cited = new LinkedHashSet<>();
    // Links to the sentences without a source of their own, and to those not yet written as text.
    private final List<String> unsourced = new ArrayList<>();
    private final List<String> formal = new ArrayList<>();
    private final List<Sentence> sentences = new ArrayList<>();
    private final List<Side> sides;
    private final List<Sentence> said;

    private final Originals originals;
    private final String domainGlossary;
    private final String html;
    private int findings;

    Comparison(Model model, Path sourceRoot, List<Resource> requirements) {
        this.model = model;
        this.names = new Names(model);
        var queries = new Queries(model);
        this.rules = new RuleText(model, names, queries);
        this.views = new ViewText(model, names, queries, rules);
        this.pages = new PageText(names, views, rules);
        this.actions = new ActionText(names, queries, views, rules, pages);
        this.values = new ValueText(names, rules);
        this.turtle = new Turtle(model);
        this.glossary = new Glossary(model, names, queries, rules);
        this.sides = requirements.stream().map(this::generated).toList();
        this.said = List.copyOf(sentences);
        this.originals = new Originals(model, sourceRoot, sides);
        this.domainGlossary = domainGlossary();
        this.html = html(sides);
    }

    String html() {
        return html;
    }

    // The two glossaries, a section each.
    String glossaries() {
        return domainGlossary + turtle.modelingGlossary(sentences);
    }

    // The number of open findings, those of the domain glossary too.
    int findings() {
        return findings;
    }

    // The generated text of each requirement.
    List<Side> sides() {
        return sides;
    }

    // The sentences of the requirements, without those of the glossary. The place of the first is n-1.
    List<Sentence> said() {
        return said;
    }

    List<String> missingQuotes() {
        return List.copyOf(originals.missingQuotes);
    }

    // Links to the sentences without a source of their own.
    List<String> unsourced() {
        return unsourced;
    }

    private String html(List<Side> sides) {
        var body = new StringBuilder();
        for (var side : sides)
            body.append("<h2 id=\"").append(Side.anchor(side.requirement)).append("\">").append(esc(label(side.requirement)))
                    .append(Acceptance.state(side.requirement)).append("</h2>\n<div class=\"pair\"><div class=\"left\"><div class=\"docs\">").append(originals.html(side))
                    .append("</div><div class=\"turtle\">").append(turtle.html(side))
                    .append("</div></div><div class=\"generated\">").append(side.html).append("</div></div>\n");
        var findings = openFindings();
        var sourceNames = Stream.concat(originals.onPage.keySet().stream(), cited.stream()).distinct()
                .map(source -> "<li data-id=\"" + Side.id(source) + "\">" + esc(label(source)) + "</li>").collect(Collectors.joining());
        this.findings = findings.values().stream().mapToInt(List::size).sum();
        return LEGEND + body + "<section id=\"findings\"><h2>Open findings</h2>" + html(findings) + "</section>\n"
                + "<ul id=\"source-names\" hidden>" + sourceNames + "</ul>\n";
    }

    // The terms of the model by kind, each with its original definition if there is an original glossary,
    // then the original terms that the model does not have.
    private String domainGlossary() {
        var sides = new LinkedHashMap<Resource, Side>();
        glossary.originalTerms().forEach(term -> sides.put(term, new Side(term)));
        var meanings = new LinkedHashMap<Resource, String>();
        for (var part : glossary.parts()) {
            var term = glossary.original(part);
            var rules = term.filter(t -> meanings.keySet().stream().noneMatch(other -> glossary.original(other).equals(term))).map(glossary::rules).orElse(List.of());
            meanings.put(part, meaning(term.map(sides::get).orElseGet(() -> new Side(null)), Stream.concat(Stream.of(glossary.definition(part)), rules.stream()).toList()));
        }
        var groups = new LinkedHashMap<String, List<List<Cell>>>();
        meanings.forEach((part, meaning) -> groups.computeIfAbsent(capital(plural(glossary.kind(part))), kind -> new ArrayList<>())
                .add(row("<span id=\"" + Glossary.place(part.getLocalName()) + "\">" + esc(glossary.name(part)) + "</span>", meaning, glossary.original(part), glossary.name(part), sides)));
        sides.keySet().stream().filter(term -> meanings.keySet().stream().noneMatch(part -> glossary.original(part).filter(term::equals).isPresent()))
                .forEach(term -> groups.computeIfAbsent("Only in the glossary of the original spec", kind -> new ArrayList<>())
                        .add(row(esc(Glossary.originalName(term)), missing(term, sides.get(term)), Optional.of(term), Glossary.originalName(term), sides)));
        return "<section id=\"glossary\" aria-label=\"Domain glossary\">\n<p>What the terms of the domain mean. The meanings are generated from the knowledge model only" + (sides.isEmpty() ? "" : "; compare them with the glossary of the original spec") + ".</p>\n"
                + GlossaryTable.html(sides.isEmpty() ? List.of("Term", "Meaning") : List.of("Term", "Meaning", "Glossary of the original spec"), groups) + "</section>\n";
    }

    private List<Cell> row(String name, String meaning, Optional<Resource> term, String known, Map<Resource, Side> sides) {
        var cells = List.of(new Cell(name, ""), new Cell(meaning, "generated"));
        if (sides.isEmpty()) return cells;
        var original = term.map(t -> (Glossary.originalName(t).equalsIgnoreCase(known) ? "" : "<b>" + esc(Glossary.originalName(t)) + "</b>") + originals.term(t, sides.get(t)))
                .orElse("<span class=\"sources\">Not in this glossary</span>");
        return Stream.concat(cells.stream(), Stream.of(new Cell(original, "original"))).toList();
    }

    private String meaning(Side side, List<Sentence> sentences) {
        var start = side.html.length();
        sentences.forEach(sentence -> say(side, "p", sentence));
        return side.html.substring(start);
    }

    // A term without a part of its own: the parts that have its meaning too.
    private String missing(Resource term, Side side) {
        var rules = glossary.rules(term);
        if (!rules.isEmpty()) return meaning(side, rules);
        var parts = glossary.parts(term);
        var missing = "The knowledge model does not have this term.";
        return parts.isEmpty() ? "<p class=\"sources\">" + missing + "</p>" : meaning(side, List.of(new Sentence(missing + " See "
                + series(parts.stream().map(part -> "<a href=\"#" + Glossary.place(part.getLocalName()) + "\">" + esc(glossary.name(part)) + "</a>").toList(), "and") + ".",
                List.of(), List.of(term))));
    }

    private Map<String, List<String>> openFindings() {
        var findings = new LinkedHashMap<String, List<String>>();
        findings.put("Quotes of the knowledge model that are not word for word in their documents", missingQuotes().stream().map(Html::esc).toList());
        findings.put("Sentences without a source of their own (<span class=\"nosrc\">dotted red line</span>)", unsourced);
        findings.put("Passages that no sentence uses (<span class=\"uncited\">pale</span>)",
                originals.onPage.entrySet().stream().filter(entry -> !cited.contains(entry.getKey()))
                        .map(entry -> esc(label(entry.getKey())) + ", under " + Side.link(entry.getValue())).toList());
        findings.put("Parts of the knowledge model not yet written as text (<span class=\"open\">orange</span>)", formal);
        findings.values().removeIf(List::isEmpty);
        return findings;
    }

    private static String html(Map<String, List<String>> findings) {
        if (findings.isEmpty()) return "<p>None.</p>";
        return findings.entrySet().stream().map(finding -> "<h3>" + finding.getKey() + ": " + finding.getValue().size() + "</h3><ul>"
                + finding.getValue().stream().map(item -> "<li>" + item + "</li>").collect(Collectors.joining()) + "</ul>")
                .collect(Collectors.joining());
    }

    // The generated side of a requirement: its views and actions, then the states and rules that none of
    // them has, then the values of the entities that all these name.
    private Side generated(Resource requirement) {
        var side = new Side(requirement);
        var entities = new LinkedHashMap<Resource, Set<Resource>>();
        Function<Resource, Set<Resource>> used = entity -> entities.computeIfAbsent(entity, e -> new LinkedHashSet<>());
        var alone = new ArrayList<Resource>();
        for (var part : Side.parts(requirement)) {
            var property = part.isAnon() ? part.getPropertyResourceValue(SH_PATH) : null;
            if (part.hasProperty(RDF.type, VIEW))
                part("View", part, views.sentences(part, used.apply(part.getPropertyResourceValue(SHOWS))), side);
            else if (part.hasProperty(RDF.type, DETAILS)) part("Page", part, pages.details(part, used), side);
            else if (part.hasProperty(RDF.type, ACTION)) part("Action", part, actions.sentences(part, used), side);
            else if (part.hasProperty(RDF.type, ENTITY) || part.hasProperty(RDF.type, EXTERNAL)) used.apply(part).addAll(properties(part));
            else if (property != null && names.entityOfShape(part).isPresent()) used.apply(names.entityOfShape(part).get()).add(property);
            else if (part.hasProperty(RDF.type, DERIVED) && names.entityOf(part).isPresent()) used.apply(names.entityOf(part).get()).add(part);
            else if (part.hasProperty(RDF.type, STATE) || model.contains(null, SH_SPARQL, part)) alone.add(part);
            else if (part.hasProperty(RDF.type, ROLE_CLASS) && !names.signIn()) part("Role", part, List.of(PageText.role(part)), side);
            else notYet(part, side);
        }
        for (var part : alone) stateOrRule(part, used, side);
        entities.forEach((entity, properties) -> values(entity, properties, side));
        return side;
    }

    // Writes a view or an action: all its sentences the first time, and under a later requirement only
    // those that come from it, with a link to the rest.
    private void part(String kind, Resource part, List<Sentence> sentences, Side side) {
        side.html.append("<h3>").append(kind).append(" ").append(quoted(label(part))).append("</h3>");
        var before = shown.putIfAbsent(part, side.requirement);
        if (before == null) {
            side.wholeParts.add(part);
            list(sentences, side);
            decisions(kind.toLowerCase(Locale.ROOT), part).forEach(sentence -> say(side, "p", sentence));
        } else {
            side.repeatedParts.add(part);
            var own = sentences.stream().filter(s -> s.sources().contains(side.requirement)).toList();
            side.html.append("<p class=\"sources\">The whole text is under ").append(Side.link(before)).append(". ")
                    .append(own.isEmpty() ? "No sentence of it names this requirement as its source." : "From this requirement:").append("</p>");
            list(own, side);
        }
    }

    // The interpretations that a part uses, and the open points about its sources.
    private List<Sentence> decisions(String kind, Resource part) {
        var sentences = new ArrayList<Sentence>();
        for (var statement : statements(part, WAS_DERIVED_FROM)) {
            var interpretation = statement.getResource();
            if (!interpretation.hasProperty(RDF.type, INTERPRETATION)) continue;
            sentences.add(new Sentence("This " + kind + " uses the interpretation " + Acceptance.link(interpretation) + ".",
                    List.of(statement), Sentence.sources(interpretation)));
        }
        var sources = resources(part, WAS_DERIVED_FROM);
        subjects(model, RDF.type, OPEN_POINT)
                .filter(point -> resources(point, WAS_DERIVED_FROM).stream().anyMatch(sources::contains))
                .sorted(Comparator.comparing(Resource::getURI))
                .forEach(point -> sentences.add(new Sentence("Not decided in the knowledge model: " + Acceptance.link(point) + ".",
                        List.of(), Sentence.sources(point))));
        return sentences;
    }

    // A state or a rule that comes from the requirement itself, if no view or action above has it already.
    private void stateOrRule(Resource part, Function<Resource, Set<Resource>> used, Side side) {
        var entity = part.getPropertyResourceValue(STATE_OF);
        var sentence = entity != null ? rules.state(part, names.noun(entity), used.apply(entity)) : rules.rule(part, "an");
        if (side.read.values().stream().anyMatch(read -> read.containsAll(sentence.reads()))) return;
        side.html.append("<h3>").append(entity != null ? "State " + quoted(label(part)) : "Rule").append("</h3>");
        say(side, "p", sentence);
    }

    // A part that this generator cannot write as text yet: its sentence reads all its statements.
    private void notYet(Resource part, Side side) {
        var name = part.isURIResource() ? label(part) : "A part of a shape";
        if (part.isURIResource()) side.wholeParts.add(part);
        side.html.append("<h3>").append(esc(name)).append("</h3>");
        say(side, "p", new Sentence(quoted(name) + ": this kind of part is not yet written as text.", statements(part), Sentence.sources(part)), "open");
    }

    // The values of an entity that the text above uses. A value that the page has already stands again
    // only under a requirement that it comes from.
    private void values(Resource entity, Set<Resource> properties, Side side) {
        var written = new ArrayList<Sentence>();
        for (var property : properties) {
            var sentence = values.sentence(entity, property);
            if (shownValues.add(List.of(entity, property)) || sentence.sources().contains(side.requirement)) written.add(sentence);
        }
        if (written.isEmpty()) return;
        side.html.append("<h3>Values of ").append(article(names.noun(entity))).append("</h3>");
        if (written.size() < properties.size())
            side.html.append("<p class=\"sources\">The other values are under an earlier requirement.</p>");
        list(written, side);
    }

    // The properties of an entity that have a shape, in the order of the shapes (sh:order).
    private List<Resource> properties(Resource entity) {
        return subjects(model, SH_TARGET_CLASS, entity).flatMap(shape -> resources(shape, SH_PROPERTY).stream())
                .filter(shape -> resource(shape, SH_PATH).filter(Resource::isURIResource).isPresent())
                .sorted(Comparator.comparing((Resource shape) -> integer(shape, SH_ORDER).orElse(Integer.MAX_VALUE))
                        .thenComparing(shape -> shape.getPropertyResourceValue(SH_PATH).getURI()))
                .map(shape -> shape.getPropertyResourceValue(SH_PATH))
                .distinct()
                .toList();
    }

    private void list(List<Sentence> sentences, Side side) {
        if (sentences.isEmpty()) return;
        side.html.append("<ol>");
        sentences.forEach(sentence -> say(side, "li", sentence));
        side.html.append("</ol>");
    }

    // Writes a sentence with its sources and statements, and records them on the side.
    private void say(Side side, String tag, Sentence sentence, String... classes) {
        sentences.add(sentence);
        var sources = sentence.sources();
        side.cited.addAll(sources);
        cited.addAll(sources);
        for (var statement : sentence.reads())
            side.read.computeIfAbsent(Turtle.top(statement.getSubject()), k -> new LinkedHashSet<>()).add(statement);
        var place = "n-" + sentences.size();
        var link = "<a href=\"#" + place + "\">" + sentence.plain() + "</a>";
        var all = new ArrayList<>(List.of(classes));
        all.add("sentence");
        if (sentence.html().contains("class=\"open\"") || all.contains("open")) formal.add(link);
        if (sources.isEmpty()) {
            all.add("nosrc");
            unsourced.add(link);
        }
        var title = sources.isEmpty() ? "No source of its own"
                : "Sources: " + sources.stream().map(Rdf::label).collect(Collectors.joining("; "));
        side.html.append("<%s id=\"%s\" class=\"%s\" data-src=\"%s\" data-t=\"%s\" title=\"%s\">%s</%s>".formatted(
                tag, place, String.join(" ", all),
                sources.stream().map(Side::id).collect(Collectors.joining(" ")),
                sentence.reads().stream().map(turtle::key).collect(Collectors.joining(" ")),
                esc(title), sentence.html() + sentence.decisions().stream().map(Acceptance::namedState).collect(Collectors.joining()), tag));
    }
}

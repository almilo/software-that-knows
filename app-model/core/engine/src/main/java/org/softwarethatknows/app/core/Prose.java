package org.softwarethatknows.app.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

// From the formal model back to text: for each requirement, the original text (the requirement and
// the passages its parts are derived from) beside a text generated from the structure of those parts.
//
// The generated text comes only from the vocabulary's terms, the names (rdfs:label, sh:name) and the
// values of the model. It never takes over a hand-written rdfs:comment or sh:description: those would
// only repeat a text, and the comparison would prove nothing. A construct that this generator cannot
// yet write as text is shown in its formal form, marked "not yet as text".
//
// Like the engine, it knows no domain.
//
// Usage: Prose <output.html> <source root> <id>... -- <model.ttl>...
//   source root: a checkout of the documents at the commit the sources name.
//   id: a requirement (FR-001), or a use case (UC-001): the requirements that its view and its
//   actions come from.
public final class Prose {

    static final String PROV = "http://www.w3.org/ns/prov#";
    static final String APP = Vocabulary.APP;
    static final String SH = Vocabulary.SH;

    static final Property DERIVED = p(PROV, "wasDerivedFrom");
    static final Property VALUE = p(PROV, "value");
    static final Property QUOTED_FROM = p(PROV, "wasQuotedFrom");
    static final Property LOCATION = p(PROV, "atLocation");
    static final Property ID = p(APP, "id");
    static final Resource USE_CASE = r(APP, "UseCase");
    static final Property USE_CASE_VIEW = p(APP, "view");
    static final Property USE_CASE_ACTION = p(APP, "action");
    static final Property ACCEPTED_ON = p(APP, "acceptedOn");
    static final Property UNIQUE = p(APP, "unique");
    static final Property SH_PROPERTY = p(SH, "property");
    static final Property MIN_COUNT = p(SH, "minCount");
    static final Property MAX_COUNT = p(SH, "maxCount");
    static final Property MIN_LENGTH = p(SH, "minLength");
    static final Property MAX_LENGTH = p(SH, "maxLength");
    static final Property MIN_INCLUSIVE = p(SH, "minInclusive");
    static final Property MAX_INCLUSIVE = p(SH, "maxInclusive");
    static final Property PATTERN = p(SH, "pattern");
    static final Property MESSAGE = p(SH, "message");
    static final Property CLASS = p(SH, "class");
    static final Resource SOURCE = r(APP, "Source");
    static final Resource REQUIREMENT = r(APP, "Requirement");
    static final Resource INTERPRETATION = r(APP, "Interpretation");
    static final Resource OPEN_POINT = r(APP, "OpenPoint");
    static final Resource DERIVED_CLASS = r(APP, "Derived");

    private final Model model;
    private final Path sourceRoot;

    Prose(Model model, Path sourceRoot) {
        this.model = model;
        this.sourceRoot = sourceRoot;
    }

    public static void main(String[] args) throws IOException {
        var split = List.of(args).indexOf("--");
        var output = Path.of(args[0]);
        var root = Path.of(args[1]);
        var model = ModelFactory.createDefaultModel();
        for (var file : List.of(args).subList(split + 1, args.length)) RDFDataMgr.read(model, file);
        var prose = new Prose(model, root);
        List<String> ids;
        try {
            ids = prose.requirementIds(List.of(args).subList(2, split));
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        Files.writeString(output, prose.page(ids));
        System.out.println("The page shows " + ids.size() + " requirements: " + String.join(" ", ids));
    }

    // The requirements that the ids name: a requirement names itself; a use case names the
    // requirements that its view and its actions come from. In the order of the ids, without repeats.
    List<String> requirementIds(List<String> ids) {
        var result = new LinkedHashSet<String>();
        for (var id : ids) {
            var named = model.listSubjectsWithProperty(ID, id).toList();
            if (named.stream().anyMatch(s -> s.hasProperty(RDF.type, REQUIREMENT))) {
                result.add(id);
            } else if (named.stream().anyMatch(s -> s.hasProperty(RDF.type, USE_CASE))) {
                named.stream().filter(s -> s.hasProperty(RDF.type, USE_CASE))
                        .flatMap(useCase -> useCaseParts(useCase).stream())
                        .flatMap(part -> part.listProperties(DERIVED).toList().stream())
                        .map(statement -> statement.getObject())
                        .filter(source -> source.isResource() && source.asResource().hasProperty(RDF.type, REQUIREMENT))
                        .map(source -> source.asResource().getProperty(ID).getString())
                        .sorted()
                        .forEach(result::add);
            } else {
                throw new IllegalArgumentException("No requirement and no use case has the id " + id + ".\n"
                        + "Requirements: " + String.join(" ", ids(REQUIREMENT)) + "\n"
                        + "Use cases: " + String.join(" ", ids(USE_CASE)));
            }
        }
        return List.copyOf(result);
    }

    private List<Resource> useCaseParts(Resource useCase) {
        var parts = new ArrayList<Resource>();
        for (var property : List.of(USE_CASE_VIEW, USE_CASE_ACTION))
            useCase.listProperties(property).forEach(statement -> parts.add(statement.getResource()));
        return parts;
    }

    private List<String> ids(Resource kind) {
        return model.listSubjectsWithProperty(RDF.type, kind).toList().stream()
                .filter(s -> s.hasProperty(ID))
                .map(s -> s.getProperty(ID).getString())
                .sorted()
                .toList();
    }

    // --- the page ---

    String page(List<String> ids) {
        var html = new StringBuilder("""
                <!DOCTYPE html>
                <html lang="en"><head><meta charset="utf-8">
                <title>Original text and generated text</title>
                <style>
                body { font: 15px/1.5 system-ui, sans-serif; margin: 2rem; color: #1d1d1f; }
                .pair { display: grid; grid-template-columns: 1fr 1fr; gap: 2rem; margin-bottom: 3rem; }
                .pair > div { min-width: 0; }
                h1 { font-size: 1.5rem; } h2 { font-size: 1.25rem; border-bottom: 1px solid #ccc; }
                h3 { font-size: 1.05rem; margin-top: 1.5rem; } h4 { font-size: .95rem; margin-bottom: .2rem; }
                .original { background: #f6f6f4; padding: 0 1rem 1rem; border-radius: 6px; }
                .generated { background: #f2f6fb; padding: 0 1rem 1rem; border-radius: 6px; }
                .open { background: #fff4e0; border-left: 3px solid #e0a030; padding: .3rem .6rem; }
                .sources { color: #666; font-size: .85rem; }
                code, pre { font: 13px ui-monospace, monospace; } pre { white-space: pre-wrap; }
                blockquote { margin: .5rem 0; padding-left: .8rem; border-left: 3px solid #bbb; }
                </style></head><body>
                <h1>Original text and generated text</h1>
                <p>Left: the requirement and the passages of the documents that its parts come from.
                Right: a text written by a program from the formal model only: the terms of the vocabulary,
                the names and the values. No hand-written comment of the model is copied.
                <span class="open">Marked like this</span>: not yet written as text by the program.</p>
                """);
        for (var id : ids) {
            var requirement = model.listSubjectsWithProperty(ID, id).toList().stream()
                    .filter(s -> s.hasProperty(RDF.type, REQUIREMENT)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No requirement " + id));
            html.append("<h2>").append(esc(label(requirement))).append("</h2>\n<div class=\"pair\">");
            html.append("<div class=\"original\">").append(original(requirement)).append("</div>");
            html.append("<div class=\"generated\">").append(generated(requirement)).append("</div>");
            html.append("</div>\n");
        }
        return html.append("</body></html>\n").toString();
    }

    // --- the original: the requirement, the whole use case documents, the other passages ---

    String original(Resource requirement) {
        var html = new StringBuilder("<h3>Requirement</h3><blockquote>")
                .append(esc(string(requirement, VALUE))).append("</blockquote>");
        var byDocument = new LinkedHashMap<Resource, List<Resource>>();
        for (var source : citedSources(requirement)) {
            if (source.equals(requirement) || !source.hasProperty(VALUE)) continue;
            byDocument.computeIfAbsent(source.getPropertyResourceValue(QUOTED_FROM), d -> new ArrayList<>()).add(source);
        }
        for (var entry : byDocument.entrySet()) {
            var document = entry.getKey();
            var file = file(document);
            html.append("<h3>").append(esc(label(document))).append("</h3>");
            if (file.isPresent() && file.get().toString().contains("/use_cases/") && Files.exists(file.get())) {
                html.append("<p class=\"sources\">The whole document.</p>").append(markdown(read(file.get())));
            } else {
                for (var source : entry.getValue())
                    html.append("<h4>").append(esc(label(source))).append("</h4><blockquote>")
                            .append(esc(string(source, VALUE))).append("</blockquote>");
            }
        }
        return html.toString();
    }

    // Every source of every part that is derived from the requirement, in the order of the model.
    Set<Resource> citedSources(Resource requirement) {
        var sources = new LinkedHashSet<Resource>();
        for (var part : parts(requirement))
            for (var source : part.listProperties(DERIVED).toList()) {
                var s = source.getResource();
                if (s.hasProperty(RDF.type, SOURCE) || s.hasProperty(RDF.type, REQUIREMENT)) sources.add(s);
            }
        return sources;
    }

    List<Resource> parts(Resource requirement) {
        return model.listSubjectsWithProperty(DERIVED, requirement).toList().stream()
                .filter(s -> !s.hasProperty(RDF.type, INTERPRETATION) && !s.hasProperty(RDF.type, OPEN_POINT))
                .toList();
    }

    // --- the generated text ---

    String generated(Resource requirement) {
        var html = new StringBuilder();
        var entities = new LinkedHashMap<Resource, Set<Resource>>();
        for (var part : parts(requirement)) {
            if (part.hasProperty(RDF.type, Vocabulary.VIEW)) html.append(view(part, entities));
            else html.append("<h3>").append(esc(label(part))).append("</h3><p class=\"open\">This kind of part is not yet written as text.</p>");
        }
        for (var entry : entities.entrySet()) html.append(entity(entry.getKey(), entry.getValue()));
        return html.toString();
    }

    String view(Resource view, Map<Resource, Set<Resource>> entities) {
        var entity = view.getPropertyResourceValue(Vocabulary.SHOWS);
        var used = entities.computeIfAbsent(entity, e -> new LinkedHashSet<>());
        var one = noun(entity);
        var all = plural(one);
        var actors = resources(view, Vocabulary.ACTOR);
        var sentences = new ArrayList<String>();

        sentences.add("Only a signed-in account with the role " + roles(actors) + " can open the view «"
                + esc(label(view)) + "».");
        for (var role : actors) sentences.add(access(entity, role, all));
        Optional.ofNullable(view.getPropertyResourceValue(Vocabulary.IN_STATE)).ifPresent(state ->
                sentences.add("The view shows only the " + all + " in the state «" + esc(label(state)) + "»."));

        var columns = list(view, Vocabulary.COLUMN).stream().map(c -> column(c.asResource(), used)).toList();
        sentences.add("Each row of the view shows one " + one + ". The row shows these values, in this sequence: "
                + series(columns, "and") + ".");

        var search = list(view, Vocabulary.SEARCH_ON);
        if (!search.isEmpty()) {
            var names = search.stream().map(path -> "the " + lower(pathName(path, used))).toList();
            sentences.add("The user can enter a search text. The view ignores the spaces at the start and at the end of the search text.");
            sentences.add("If the search text is then empty, the view shows all the " + all + " that the account can see.");
            sentences.add("If not, the view shows only the " + all + " for which " + series(names, "or")
                    + " contains the search text. For this comparison, an upper-case letter and its lower-case letter are equal.");
        }

        sentences.addAll(order(view, used, all));

        var empty = string(view, Vocabulary.EMPTY_TEXT);
        var noMatch = Optional.ofNullable(view.getProperty(Vocabulary.NO_MATCH_TEXT)).map(s -> s.getString());
        sentences.add("If the account can see no " + one + ", the view shows the text “" + esc(empty) + "” instead of the rows.");
        if (!search.isEmpty())
            sentences.add("If the account can see one or more " + all + ", but no " + one
                    + " agrees with the search text, the view shows the text “" + esc(noMatch.orElse(empty)) + "” instead of the rows.");

        for (var action : resources(view, Vocabulary.ROW_ACTION)) {
            var doers = resources(action, Vocabulary.ACTOR).stream().filter(actors::contains).toList();
            sentences.add("On each row, the view offers the action «" + esc(label(action)) + "» for the " + one
                    + " of the row, but only to an account with the role " + roles(doers) + ".");
        }
        for (var action : resources(view, Vocabulary.VIEW_ACTION)) {
            var doers = resources(action, Vocabulary.ACTOR).stream().filter(actors::contains).toList();
            sentences.add("The view offers the action «" + esc(label(action)) + "», which is not for one row, only to an account with the role "
                    + roles(doers) + ".");
        }

        var html = new StringBuilder("<h3>View «").append(esc(label(view))).append("»</h3><ol>");
        sentences.forEach(s -> html.append("<li>").append(s).append("</li>"));
        html.append("</ol>").append(decisions(view));
        return html.toString();
    }

    // Who sees which rows: app:readableBy of the entity, for one role.
    String access(Resource entity, Resource role, String all) {
        var holders = new ArrayList<Resource>(List.of(entity));
        holders.addAll(model.listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, entity).toList());
        var rules = holders.stream()
                .flatMap(h -> h.listProperties(Vocabulary.READABLE_BY).toList().stream())
                .map(s -> s.getResource())
                .filter(rule -> role.equals(rule.getPropertyResourceValue(Vocabulary.ROLE)))
                .toList();
        var who = "For an account with the role " + roleName(role) + ", the view shows ";
        if (rules.isEmpty()) return who + "no " + all + ".";
        if (rules.stream().anyMatch(rule -> !rule.hasProperty(Vocabulary.WHEN))) return who + "all the " + all + ".";
        return who + "only the " + all + " for which this condition is true: <span class=\"open\">not yet as text: <code>"
                + esc(rules.getFirst().getPropertyResourceValue(Vocabulary.WHEN).getProperty(Vocabulary.SH_ASK).getString())
                + "</code></span>";
    }

    List<String> order(Resource view, Set<Resource> used, String all) {
        var keys = list(view, Vocabulary.ORDER_BY).stream().map(RDFNode::asResource).toList();
        if (keys.isEmpty()) return List.of("The sequence of the rows is not specified.");
        var sentences = new ArrayList<String>();
        var caseless = new ArrayList<String>();
        var texts = false;
        for (int i = 0; i < keys.size(); i++) {
            var key = keys.get(i);
            var path = key.getProperty(Vocabulary.SH_PATH).getObject();
            var name = "the " + lower(pathName(path, used));
            var datatype = datatype(path);
            var direction = direction(datatype, key.hasLiteral(Vocabulary.DESCENDING, true));
            texts |= datatype.equals(SH_STRING);
            if (key.hasLiteral(Vocabulary.IGNORE_CASE, true)) caseless.add(name);
            if (i == 0) sentences.add("The view sorts the rows by " + name + ", " + direction + ".");
            else {
                var before = keys.subList(0, i).stream()
                        .map(k -> "the " + lower(pathName(k.getProperty(Vocabulary.SH_PATH).getObject(), used))).toList();
                sentences.add("If two or more rows have the same " + series(before.stream().map(b -> b.substring(4)).toList(), "and")
                        + ", the view sorts them by " + name + ", " + direction + ".");
            }
        }
        if (!caseless.isEmpty())
            sentences.add("For " + series(caseless, "and") + ", the view does not compare upper-case and lower-case letters: two texts that are different only in upper-case and lower-case letters are the same.");
        if (texts) sentences.add(collation());
        return sentences;
    }

    // The rule for the order of texts, from the vocabulary's meaning of app:collation.
    String collation() {
        var ontology = model.listSubjectsWithProperty(Vocabulary.COLLATION).toList();
        var collation = ontology.isEmpty() ? null : ontology.getFirst().getPropertyResourceValue(Vocabulary.COLLATION);
        if (collation == null) return "The view compares texts by the numbers of their Unicode characters.";
        if (collation.equals(Vocabulary.UNICODE_ROOT))
            return "The view compares texts by the Unicode root collation (CLDR root, ICU locale “und”): first it compares the letters without their accents, then the accents, then upper-case and lower-case letters. Thus “Ö” comes between “O” and “P”.";
        return "<span class=\"open\">not yet as text: the collation " + esc(collation.getURI()) + "</span>";
    }

    static final String SH_STRING = "http://www.w3.org/2001/XMLSchema#string";

    static String direction(String datatype, boolean descending) {
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> descending ? "in reverse alphabetical sequence" : "in alphabetical sequence";
            case "dateTime", "date" -> descending ? "from the latest to the earliest" : "from the earliest to the latest";
            case "integer", "decimal" -> descending ? "from the largest to the smallest" : "from the smallest to the largest";
            default -> descending ? "in descending sequence" : "in ascending sequence";
        };
    }

    // A column: its name, and, for a path through other entities, what the value is.
    String column(Resource column, Set<Resource> used) {
        var path = column.getProperty(Vocabulary.SH_PATH).getObject();
        var name = Optional.ofNullable(column.getProperty(Vocabulary.SH_NAME)).map(s -> s.getString())
                .orElseGet(() -> pathName(path, used));
        var steps = steps(path);
        if (steps.size() == 1) return "«" + esc(name) + "»";
        return "«" + esc(name) + "» (" + esc(pathName(path, used)) + ")";
    }

    // "Name" for a property; "the name of the owner" for a sequence path.
    String pathName(RDFNode path, Set<Resource> used) {
        var steps = steps(path);
        if (steps.size() == 1) {
            used.add(steps.getFirst());
            return propertyName(steps.getFirst());
        }
        var names = new ArrayList<String>();
        for (var step : steps) names.addFirst("the " + lower(propertyName(step)));
        return String.join(" of ", names).substring(4);
    }

    List<Resource> steps(RDFNode path) {
        if (path.isURIResource()) return List.of(path.asResource());
        return path.as(RDFList.class).asJavaList().stream().map(RDFNode::asResource).toList();
    }

    String datatype(RDFNode path) {
        var steps = steps(path);
        return shapes(steps.getLast()).stream()
                .map(s -> s.getPropertyResourceValue(Vocabulary.SH_DATATYPE)).filter(java.util.Objects::nonNull)
                .map(Resource::getURI).findFirst().orElse("");
    }

    // The interpretations and open points that bear on a part: those derived from its sources, or
    // that it is derived from.
    String decisions(Resource part) {
        var sources = part.listProperties(DERIVED).toList().stream().map(s -> s.getResource()).collect(Collectors.toSet());
        var html = new StringBuilder();
        for (var interpretation : sources.stream().filter(s -> s.hasProperty(RDF.type, INTERPRETATION)).sorted(BY_IRI).toList()) {
            var accepted = Optional.ofNullable(interpretation.getProperty(ACCEPTED_ON)).map(s -> s.getString());
            html.append("<p>This view uses the interpretation «").append(esc(label(interpretation))).append("». ")
                    .append(accepted.map(d -> "A person accepted it on " + d + ".").orElse("No person has accepted it yet."))
                    .append("</p>");
        }
        var open = model.listSubjectsWithProperty(RDF.type, OPEN_POINT).toList().stream()
                .filter(point -> point.listProperties(DERIVED).toList().stream().anyMatch(s -> sources.contains(s.getResource())))
                .sorted(BY_IRI).toList();
        for (var point : open)
            html.append("<p>Not decided in the model: «").append(esc(label(point))).append("».</p>");
        var cited = sources.stream().filter(s -> s.hasProperty(RDF.type, SOURCE) || s.hasProperty(RDF.type, REQUIREMENT))
                .map(this::shortLabel).sorted().toList();
        html.append("<p class=\"sources\">Sources: ").append(esc(String.join("; ", cited))).append("</p>");
        return html.toString();
    }

    static final Comparator<Resource> BY_IRI = Comparator.comparing(Resource::getURI);

    // The values of an entity that the text above uses, from the shapes of its properties.
    String entity(Resource entity, Set<Resource> used) {
        var one = noun(entity);
        var html = new StringBuilder("<h3>Values of a ").append(one).append("</h3><ol>");
        for (var property : used) {
            var name = "«" + esc(propertyName(property)) + "»";
            var sentences = new ArrayList<String>();
            // The shape with a datatype first, a uniqueness shape after it.
            var own = shapes(property).stream().filter(shape -> entity.equals(owner(shape)))
                    .sorted(Comparator.comparing((Resource shape) -> shape.hasProperty(UNIQUE))).toList();
            for (var shape : own) {
                var min = integer(shape, MIN_COUNT);
                var max = integer(shape, MAX_COUNT);
                if (min.isPresent() || max.isPresent()) sentences.add(count(one, name, min.orElse(0), max));
                Optional.ofNullable(shape.getPropertyResourceValue(Vocabulary.SH_DATATYPE)).ifPresent(type ->
                        sentences.add(valueRule(name, type.getURI(), shape)));
                Optional.ofNullable(shape.getProperty(PATTERN)).ifPresent(p ->
                        sentences.add(name + " agrees with the regular expression <code>" + esc(p.getString()) + "</code>."));
                if (shape.hasLiteral(UNIQUE, true)) {
                    var message = Optional.ofNullable(shape.getProperty(MESSAGE)).map(s -> s.getString())
                            .map(m -> m.endsWith(".") ? m.substring(0, m.length() - 1) : m);
                    sentences.add("No two " + plural(one) + " have the same " + name + "."
                            + message.map(m -> " If a change gives two " + plural(one) + " the same " + name
                                    + ", the change is refused with the message “" + esc(m) + ".”").orElse(""));
                }
            }
            if (isDerived(entity, property))
                sentences.add("<span class=\"open\">not yet as text: a rule calculates " + name + ".</span>");
            html.append("<li>").append(String.join(" ", sentences)).append("</li>");
        }
        return html.append("</ol>").toString();
    }

    String count(String one, String name, int min, Optional<Integer> max) {
        if (max.isPresent() && max.get() == 1) return (min == 1 ? "Each " + one + " has exactly one " : "A " + one + " has zero or one ") + name + ".";
        if (max.isPresent()) return "A " + one + " has " + min + " to " + max.get() + " values " + name + ".";
        return "A " + one + " has " + (min == 0 ? "zero or more" : min + " or more") + " values " + name + ".";
    }

    String valueRule(String name, String datatype, Resource shape) {
        var minLength = integer(shape, MIN_LENGTH);
        var maxLength = integer(shape, MAX_LENGTH);
        var minimum = integer(shape, MIN_INCLUSIVE);
        var maximum = integer(shape, MAX_INCLUSIVE);
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> name + " is a text" + range(minLength, maxLength, "characters") + ".";
            case "integer" -> name + " is a whole number" + range(minimum, maximum, "") + ".";
            case "dateTime" -> name + " is a date and a time of day, without a time zone.";
            default -> name + " has the datatype <code>" + esc(datatype) + "</code>.";
        };
    }

    static String range(Optional<Integer> min, Optional<Integer> max, String unit) {
        var u = unit.isEmpty() ? "" : " " + unit;
        if (min.isPresent() && max.isPresent()) return " of " + min.get() + " to " + max.get() + u;
        if (min.isPresent()) return " of " + min.get() + " or more" + u;
        if (max.isPresent()) return " of " + max.get() + " or fewer" + u;
        return "";
    }

    boolean isDerived(Resource entity, Resource property) {
        return property.hasProperty(RDF.type, DERIVED_CLASS)
                || model.listResourcesWithProperty(Vocabulary.SH_TARGET_CLASS, entity).toList().stream()
                        .anyMatch(shape -> shape.hasProperty(Vocabulary.SH_RULE) && shapes(property).stream()
                                .anyMatch(s -> !s.hasProperty(MIN_COUNT) && s.hasProperty(Vocabulary.SH_DATATYPE)
                                        && entity.equals(owner(s)))
                                && ruleConstructs(shape, property));
    }

    boolean ruleConstructs(Resource shape, Resource property) {
        return shape.listProperties(Vocabulary.SH_RULE).toList().stream()
                .map(s -> s.getResource().getProperty(Vocabulary.SH_CONSTRUCT))
                .filter(java.util.Objects::nonNull)
                .anyMatch(c -> c.getString().contains(property.getLocalName()));
    }

    List<Resource> shapes(Resource property) {
        return model.listSubjectsWithProperty(Vocabulary.SH_PATH, property).toList();
    }

    Resource owner(Resource propertyShape) {
        return model.listSubjectsWithProperty(SH_PROPERTY, propertyShape).toList().stream()
                .map(node -> node.getPropertyResourceValue(Vocabulary.SH_TARGET_CLASS))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    // --- names ---

    String propertyName(Resource property) {
        return shapes(property).stream().map(s -> s.getProperty(Vocabulary.SH_NAME)).filter(java.util.Objects::nonNull)
                .map(s -> s.getString()).findFirst().orElse(property.getLocalName());
    }

    String noun(Resource entity) {
        return lower(label(entity));
    }

    String roles(List<Resource> roles) {
        return series(roles.stream().map(this::roleName).toList(), "or");
    }

    String roleName(Resource role) {
        return "«" + esc(label(role)) + "»";
    }

    // "Name" -> "name"; an abbreviation such as "URL" stays.
    static String lower(String name) {
        if (name.length() > 1 && Character.isUpperCase(name.charAt(1))) return name;
        return name.isEmpty() ? name : Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    static String plural(String noun) {
        if (noun.matches(".*[^aeiou]y")) return noun.substring(0, noun.length() - 1) + "ies";
        if (noun.matches(".*(s|x|ch|sh)")) return noun + "es";
        return noun + "s";
    }

    static String series(List<String> items, String conjunction) {
        if (items.size() <= 1) return String.join("", items);
        return String.join(", ", items.subList(0, items.size() - 1)) + " " + conjunction + " " + items.getLast();
    }

    String label(Resource resource) {
        var labels = resource.listProperties(RDFS.label).toList().stream().map(s -> s.getLiteral()).toList();
        return labels.stream().filter(l -> l.getLanguage().equals("en")).findFirst()
                .or(() -> labels.stream().findFirst()).map(Literal::getString)
                .orElse(resource.isURIResource() ? resource.getLocalName() : "?");
    }

    String shortLabel(Resource source) {
        return label(source);
    }

    // --- the documents ---

    Optional<Path> file(Resource document) {
        if (document == null || !document.hasProperty(LOCATION)) return Optional.empty();
        var url = document.getPropertyResourceValue(LOCATION).getURI();
        var matcher = Pattern.compile("/blob/[0-9a-f]+/(.*)$").matcher(url);
        return matcher.find() ? Optional.of(sourceRoot.resolve(matcher.group(1))) : Optional.empty();
    }

    static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // A small part of Markdown, enough for the documents: headings, lists, paragraphs, bold, code.
    static String markdown(String text) {
        var html = new StringBuilder();
        String list = null;
        var paragraph = new ArrayList<String>();
        for (var line : (text + "\n").lines().toList()) {
            var heading = Pattern.compile("^(#{1,6})\\s+(.*)").matcher(line);
            var bullet = Pattern.compile("^\\s*[-*]\\s+(.*)").matcher(line);
            var number = Pattern.compile("^\\s*\\d+\\.\\s+(.*)").matcher(line);
            String kind = bullet.matches() ? "ul" : number.matches() ? "ol" : null;
            if (heading.matches() || kind != null || line.isBlank()) {
                if (!paragraph.isEmpty()) {
                    html.append("<p>").append(String.join("<br>", paragraph.stream().map(Prose::inline).toList())).append("</p>");
                    paragraph.clear();
                }
                if (list != null && !list.equals(kind)) {
                    html.append("</").append(list).append(">");
                    list = null;
                }
            }
            if (heading.matches()) {
                var level = Math.min(heading.group(1).length() + 2, 6);
                html.append("<h").append(level).append(">").append(inline(heading.group(2))).append("</h").append(level).append(">");
            } else if (kind != null) {
                if (list == null) html.append("<").append(list = kind).append(">");
                html.append("<li>").append(inline((bullet.matches() ? bullet : number).group(1))).append("</li>");
            } else if (!line.isBlank()) paragraph.add(line.strip());
        }
        if (list != null) html.append("</").append(list).append(">");
        return html.toString();
    }

    static String inline(String text) {
        return esc(text).replaceAll("\\*\\*(.+?)\\*\\*", "<strong>$1</strong>")
                .replaceAll("`(.+?)`", "<code>$1</code>")
                .replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1")
                .replaceAll("(?<![\\w])_(.+?)_(?![\\w])", "<em>$1</em>");
    }

    // --- small helpers ---

    List<Resource> resources(Resource subject, Property property) {
        return subject.listProperties(property).toList().stream().map(s -> s.getResource()).sorted(BY_IRI).toList();
    }

    List<RDFNode> list(Resource subject, Property property) {
        var head = subject.getPropertyResourceValue(property);
        return head == null ? List.of() : head.as(RDFList.class).asJavaList();
    }

    static String string(Resource subject, Property property) {
        var statement = subject.getProperty(property);
        return statement == null ? "" : statement.getString();
    }

    static Optional<Integer> integer(Resource subject, Property property) {
        return Optional.ofNullable(subject.getProperty(property)).map(s -> s.getInt());
    }

    static String esc(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static Property p(String namespace, String name) {
        return ResourceFactory.createProperty(namespace, name);
    }

    static Resource r(String namespace, String name) {
        return ResourceFactory.createResource(namespace + name);
    }
}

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
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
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
    static final Property SH_SPARQL = p(SH, "sparql");
    static final Property SH_ORDER = p(SH, "order");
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
    static final Resource ENTITY = r(APP, "Entity");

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
        if (!prose.unsourced.isEmpty())
            System.out.println("Sentences without a source of their own: " + prose.unsourced.size() + " (a dotted red line on the page)");
        if (!prose.missingQuotes.isEmpty())
            System.out.println("Quotes that are not in their documents: " + String.join("; ", prose.missingQuotes));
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

    // What the last page found: quotes that are not in their documents, and sentences without a
    // source of their own.
    final List<String> missingQuotes = new ArrayList<>();
    final List<String> unsourced = new ArrayList<>();
    private final Map<Statement, String> keys = new LinkedHashMap<>();

    // The generated side of one requirement: its HTML, the sources its sentences cite, and the
    // statements they were written from, under the subject that the Turtle shows them in.
    static final class Side {
        final StringBuilder html = new StringBuilder();
        final Set<Resource> cited = new LinkedHashSet<>();
        final Map<Resource, Set<Statement>> read = new LinkedHashMap<>();
        final Set<Resource> wholeParts = new LinkedHashSet<>();
    }

    // A sentence: the statements of the model it was written from, and the sources it has besides
    // theirs (those of a part as a whole, of an interpretation).
    record Sentence(String html, List<Statement> reads, Set<Resource> extra) {
        Sentence(String html, List<Statement> reads) {
            this(html, reads, Set.of());
        }
    }

    String page(List<String> ids) {
        missingQuotes.clear();
        unsourced.clear();
        keys.clear();
        var body = new StringBuilder();
        for (var id : ids) {
            var requirement = model.listSubjectsWithProperty(ID, id).toList().stream()
                    .filter(s -> s.hasProperty(RDF.type, REQUIREMENT)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No requirement " + id));
            var side = generated(requirement);
            body.append("<h2>").append(esc(label(requirement))).append("</h2>\n<div class=\"pair\">")
                    .append("<div class=\"left\"><div class=\"docs\">").append(original(requirement, side)).append("</div>")
                    .append("<div class=\"turtle\">").append(turtle(side)).append("</div></div>")
                    .append("<div class=\"generated\">").append(side.html).append("</div>")
                    .append("</div>\n");
        }
        return HEAD + summary() + "<main>" + body + "</main>" + SCRIPT + "</body></html>\n";
    }

    private String summary() {
        var html = new StringBuilder();
        if (!missingQuotes.isEmpty()) {
            html.append("<div class=\"warning\"><strong>").append(missingQuotes.size())
                    .append(" quotes are not in their documents</strong> (after the Markdown and the references in brackets are removed):<ul>");
            missingQuotes.forEach(q -> html.append("<li>").append(esc(q)).append("</li>"));
            html.append("</ul></div>");
        }
        if (!unsourced.isEmpty())
            html.append("<div class=\"notice\">").append(unsourced.size())
                    .append(" sentences have no source of their own: they have a dotted red line.</div>");
        return html.toString();
    }

    static final String HEAD = """
            <!DOCTYPE html>
            <html lang="en"><head><meta charset="utf-8">
            <title>Original text and generated text</title>
            <style>
            body { font: 15px/1.5 system-ui, sans-serif; margin: 0; color: #1d1d1f; }
            header { position: sticky; top: 0; z-index: 2; background: #fff; border-bottom: 1px solid #ddd; padding: .5rem 2rem; }
            header h1 { font-size: 1.3rem; margin: .2rem 0; } header p { margin: .2rem 0; font-size: .9rem; }
            main { padding: 0 2rem 2rem; }
            .pair { display: grid; grid-template-columns: 1fr 1fr; gap: 1.5rem; margin-bottom: 3rem; }
            .pair > div { min-width: 0; max-height: 78vh; overflow: auto; border-radius: 6px; padding: 0 1rem 1rem; }
            .left { background: #f6f6f4; } .generated { background: #f2f6fb; }
            body.turtle-mode .docs, body:not(.turtle-mode) .turtle { display: none; }
            h2 { font-size: 1.25rem; border-bottom: 1px solid #ccc; margin-top: 2rem; }
            h3 { font-size: 1.05rem; margin-top: 1.5rem; } h4 { font-size: .95rem; margin-bottom: .2rem; }
            .open { background: #fff4e0; border-left: 3px solid #e0a030; padding: .3rem .6rem; }
            .sources { color: #666; font-size: .85rem; }
            code, pre { font: 13px ui-monospace, monospace; } pre { white-space: pre-wrap; }
            blockquote { margin: .5rem 0; padding-left: .8rem; border-left: 3px solid #bbb; }
            .sentence { cursor: pointer; border-radius: 3px; }
            .uncited { opacity: .5; }
            .nosrc { text-decoration: underline dotted #c04040; text-underline-offset: 3px; }
            .missing { border-left: 3px solid #c04040; }
            .hit { background: #ffe58a !important; opacity: 1 !important; }
            .pinned { outline: 2px solid #3a6fd8; }
            pre.ttl { font: 12.5px/1.45 ui-monospace, monospace; background: #fff; padding: .6rem; border-radius: 4px; }
            .annotation { color: #2a7a4a; }
            .warning { background: #fde8e8; border-left: 4px solid #c04040; margin: 1rem 2rem; padding: .4rem 1rem; }
            .notice { background: #f4f4f4; border-left: 4px solid #999; margin: 1rem 2rem; padding: .4rem 1rem; }
            button { font: inherit; padding: .1rem .6rem; border: 1px solid #aaa; background: #fff; border-radius: 4px; cursor: pointer; }
            button.active { background: #1d1d1f; color: #fff; border-color: #1d1d1f; }
            </style></head><body>
            <header>
            <h1>Original text and generated text</h1>
            <p>Right: a text that a program wrote from the model only. Left:
            <button data-mode="docs" class="active">Original documents</button>
            <button data-mode="turtle">The model (Turtle)</button></p>
            <p>Point at a sentence: its sources light up on the left; in the Turtle, the statements it was written from.
            Click a sentence to keep the light while you scroll; click it again to stop. Point at a passage or a
            statement on the left: the sentences that use it light up. <span class="uncited">Pale</span>: no sentence
            uses this passage. <span class="nosrc">Dotted red line</span>: a sentence without a source of its own.
            <span class="open">Orange</span>: not yet written as text.</p>
            </header>
            """;

    static final String SCRIPT = """
            <script>
            (() => {
              const list = (el, key) => (el.dataset[key] || '').split(' ').filter(Boolean);
              const shared = (a, b) => a.some(x => b.includes(x));
              let pinned = null;
              const clear = () => document.querySelectorAll('.hit').forEach(e => e.classList.remove('hit'));
              const turtle = () => document.body.classList.contains('turtle-mode');
              function reveal(box, el) {
                const top = el.getBoundingClientRect().top - box.getBoundingClientRect().top;
                if (top < 0 || top > box.clientHeight - 40) box.scrollBy({ top: top - 60, behavior: 'smooth' });
              }
              function light(sentence) {
                clear();
                sentence.classList.add('hit');
                const pair = sentence.closest('.pair');
                const hits = turtle()
                  ? [...pair.querySelectorAll('.turtle [data-t]')].filter(e => list(sentence, 't').includes(e.dataset.t))
                  : [...pair.querySelectorAll('.docs [data-src]')].filter(e => shared(list(e, 'src'), list(sentence, 'src')));
                hits.forEach(e => e.classList.add('hit'));
                if (hits.length) reveal(pair.querySelector('.left'), hits[0]);
              }
              function lightFrom(el, match) {
                clear();
                el.classList.add('hit');
                el.closest('.pair').querySelectorAll('.generated .sentence').forEach(s => { if (match(s)) s.classList.add('hit'); });
              }
              document.querySelectorAll('.generated .sentence').forEach(s => {
                s.addEventListener('mouseenter', () => { if (!pinned) light(s); });
                s.addEventListener('mouseleave', () => { if (!pinned) clear(); });
                s.addEventListener('click', () => {
                  pinned?.classList.remove('pinned');
                  if (pinned === s) { pinned = null; clear(); return; }
                  pinned = s; s.classList.add('pinned'); light(s);
                });
              });
              document.querySelectorAll('.docs [data-src]').forEach(p => {
                p.addEventListener('mouseenter', () => { if (!pinned) lightFrom(p, s => shared(list(s, 'src'), list(p, 'src'))); });
                p.addEventListener('mouseleave', () => { if (!pinned) clear(); });
              });
              document.querySelectorAll('.turtle').forEach(box => {
                box.addEventListener('mouseover', e => {
                  const span = e.target.closest('[data-t]');
                  if (pinned || !span) return;
                  lightFrom(span, s => list(s, 't').includes(span.dataset.t));
                });
                box.addEventListener('mouseleave', () => { if (!pinned) clear(); });
              });
              document.querySelectorAll('[data-mode]').forEach(b => b.addEventListener('click', () => {
                document.body.classList.toggle('turtle-mode', b.dataset.mode === 'turtle');
                document.querySelectorAll('[data-mode]').forEach(x => x.classList.toggle('active', x === b));
                if (pinned) light(pinned); else clear();
              }));
            })();
            </script>
            """;

    // --- the original: the requirement, the whole use case documents, the other passages ---

    String original(Resource requirement, Side side) {
        var html = new StringBuilder("<h3>Requirement</h3>")
                .append(passage(requirement, side, "blockquote", esc(string(requirement, VALUE))));
        var sources = new LinkedHashSet<Resource>(citedSources(requirement));
        sources.addAll(side.cited);
        var byDocument = new LinkedHashMap<Resource, List<Resource>>();
        for (var source : sources) {
            if (source.equals(requirement) || !source.hasProperty(VALUE)) continue;
            byDocument.computeIfAbsent(source.getPropertyResourceValue(QUOTED_FROM), d -> new ArrayList<>()).add(source);
        }
        for (var entry : byDocument.entrySet()) {
            var document = entry.getKey();
            var file = file(document).filter(Files::exists);
            html.append("<h3>").append(esc(label(document))).append("</h3>");
            if (file.isPresent() && file.get().toString().contains("/use_cases/")) {
                var text = read(file.get());
                entry.getValue().forEach(source -> checkQuote(source, text));
                html.append("<p class=\"sources\">The whole document; the passages that the model quotes are marked.</p>")
                        .append(markdown(text, block -> marks(block, entry.getValue(), side)));
            } else {
                for (var source : entry.getValue()) {
                    file.ifPresent(f -> checkQuote(source, read(f)));
                    html.append("<h4>").append(esc(label(source))).append("</h4>")
                            .append(passage(source, side, "blockquote", esc(string(source, VALUE))));
                }
            }
        }
        return html.toString();
    }

    // A passage of one source: marked with its id, pale if no sentence cites it.
    private String passage(Resource source, Side side, String tag, String content) {
        var classes = new ArrayList<String>();
        if (!side.cited.contains(source)) classes.add("uncited");
        if (missingQuotes.contains(label(source))) classes.add("missing");
        return "<" + tag + " data-src=\"" + id(source) + "\"" + (classes.isEmpty() ? "" : " class=\"" + String.join(" ", classes) + "\"")
                + " title=\"" + esc(label(source)) + "\">" + content + "</" + tag + ">";
    }

    // The attributes of a block of a whole document: the sources whose quotes it is a part of.
    private String marks(String block, List<Resource> sources, Side side) {
        var ids = new ArrayList<String>();
        var labels = new ArrayList<String>();
        var cited = false;
        for (var source : sources)
            if (Quotes.partOf(block, Quotes.fragments(string(source, VALUE)))) {
                ids.add(id(source));
                labels.add(label(source));
                cited |= side.cited.contains(source);
            }
        if (ids.isEmpty()) return "";
        return " data-src=\"" + String.join(" ", ids) + "\"" + (cited ? "" : " class=\"uncited\"")
                + " title=\"" + esc(String.join("; ", labels)) + "\"";
    }

    private void checkQuote(Resource source, String document) {
        if (!Quotes.found(document, string(source, VALUE)) && !missingQuotes.contains(label(source)))
            missingQuotes.add(label(source));
    }

    // The id of a source on the page.
    static String id(Resource source) {
        return "s-" + source.getLocalName();
    }

    // Every source of every part that is derived from the requirement, in the order of the model.
    Set<Resource> citedSources(Resource requirement) {
        var sources = new LinkedHashSet<Resource>();
        for (var part : parts(requirement))
            for (var source : part.listProperties(DERIVED).toList()) {
                var s = source.getResource();
                if (isSource(s)) sources.add(s);
            }
        return sources;
    }

    boolean isSource(Resource resource) {
        return resource.hasProperty(RDF.type, SOURCE) || resource.hasProperty(RDF.type, REQUIREMENT);
    }

    // The parts derived from the requirement: named parts, and the property shapes, constraints and
    // rules of a shape. Not the smaller nodes that carry their own sources (a column, an access
    // rule, an annotation): the sentences of their part show those.
    List<Resource> parts(Resource requirement) {
        return model.listSubjectsWithProperty(DERIVED, requirement).toList().stream()
                .filter(s -> !s.hasProperty(RDF.type, INTERPRETATION) && !s.hasProperty(RDF.type, OPEN_POINT))
                .filter(s -> s.isURIResource() || model.contains(null, SH_PROPERTY, s) || model.contains(null, SH_SPARQL, s))
                .sorted(Comparator.comparing((Resource s) -> s.isAnon()).thenComparing(s -> s.isAnon() ? "" : s.getURI()))
                .toList();
    }

    // --- the model as Turtle ---

    // The statements that the sentences of a side were written from, under their subjects. A whole
    // part (a view, an action) shows all its statements; another subject (a shape) only the branches
    // that lead to a statement a sentence read.
    String turtle(Side side) {
        var printer = new Turtle(model, keys);
        var html = new StringBuilder("<p class=\"sources\">The statements of the model that the sentences on the right were written from. Green: the sources of one statement (an RDF 1.2 annotation).</p>");
        for (var entry : side.read.entrySet()) {
            var top = entry.getKey();
            var onPath = new LinkedHashSet<RDFNode>();
            for (var statement : entry.getValue()) ancestors(statement.getSubject(), top, onPath);
            var whole = side.wholeParts.contains(top);
            html.append(printer.block(top, s -> whole || entry.getValue().contains(s) || onPath.contains(s.getObject())));
        }
        return html.toString();
    }

    // The subject that the Turtle shows a node in: the named resource above its blank nodes.
    Resource top(Resource node) {
        var current = node;
        for (int depth = 0; depth < 50 && current.isAnon(); depth++) {
            var parents = model.listStatements(null, null, current).toList();
            if (parents.isEmpty()) break;
            current = parents.getFirst().getSubject();
        }
        return current;
    }

    private void ancestors(Resource node, Resource top, Set<RDFNode> nodes) {
        var current = node;
        for (int depth = 0; depth < 50 && !current.equals(top) && current.isAnon(); depth++) {
            nodes.add(current);
            var parents = model.listStatements(null, null, current).toList();
            if (parents.isEmpty()) break;
            current = parents.getFirst().getSubject();
        }
    }

    // --- the generated text ---

    Side generated(Resource requirement) {
        var side = new Side();
        var entities = new LinkedHashMap<Resource, Set<Resource>>();
        for (var part : parts(requirement)) {
            if (part.hasProperty(RDF.type, Vocabulary.VIEW)) view(part, entities, side);
            else if (part.hasProperty(RDF.type, ENTITY)) entities.computeIfAbsent(part, e -> new LinkedHashSet<>()).addAll(properties(part));
            else if (part.isAnon() && part.hasProperty(Vocabulary.SH_PATH) && owner(part) != null)
                entities.computeIfAbsent(owner(part), e -> new LinkedHashSet<>()).add(part.getPropertyResourceValue(Vocabulary.SH_PATH));
            else notYet(part, side);
        }
        for (var entry : entities.entrySet()) entity(entry.getKey(), entry.getValue(), side);
        return side;
    }

    // A part that this generator cannot write as text yet: its sentence reads all its statements.
    private void notYet(Resource part, Side side) {
        var name = part.isURIResource() ? label(part)
                : part.hasProperty(MESSAGE) ? "Invariant “" + string(part, MESSAGE) + "”" : "A part of a shape";
        if (part.isURIResource()) side.wholeParts.add(part);
        side.html.append("<h3>").append(esc(name)).append("</h3>");
        say(side, "p", new Sentence("This kind of part is not yet written as text.", part.listProperties().toList(), sources(part)), "open");
    }

    // The properties of an entity that have a shape, in the order of the shapes (sh:order).
    private List<Resource> properties(Resource entity) {
        return model.listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, entity).toList().stream()
                .flatMap(shape -> shape.listProperties(SH_PROPERTY).toList().stream())
                .map(s -> s.getResource())
                .filter(shape -> shape.hasProperty(Vocabulary.SH_PATH) && shape.getProperty(Vocabulary.SH_PATH).getObject().isURIResource())
                .sorted(Comparator.comparing((Resource shape) -> integer(shape, SH_ORDER).orElse(Integer.MAX_VALUE))
                        .thenComparing(shape -> shape.getPropertyResourceValue(Vocabulary.SH_PATH).getURI()))
                .map(shape -> shape.getPropertyResourceValue(Vocabulary.SH_PATH))
                .distinct()
                .toList();
    }

    // Writes a sentence with its sources and statements, and records them on the side.
    private void say(Side side, String tag, Sentence sentence, String... classes) {
        var sources = new java.util.TreeSet<Resource>(BY_IRI);
        for (var statement : sentence.reads()) sources.addAll(sources(statement));
        sentence.extra().stream().filter(this::isSource).forEach(sources::add);
        side.cited.addAll(sources);
        for (var statement : sentence.reads())
            side.read.computeIfAbsent(top(statement.getSubject()), k -> new LinkedHashSet<>()).add(statement);
        var all = new ArrayList<>(List.of(classes));
        all.add("sentence");
        if (sources.isEmpty()) {
            all.add("nosrc");
            unsourced.add(sentence.html().replaceAll("<[^>]+>", ""));
        }
        var title = sources.isEmpty() ? "No source of its own"
                : "Sources: " + String.join("; ", sources.stream().map(this::label).toList());
        side.html.append("<").append(tag).append(" class=\"").append(String.join(" ", all)).append("\"")
                .append(" data-src=\"").append(String.join(" ", sources.stream().map(Prose::id).toList())).append("\"")
                .append(" data-t=\"").append(String.join(" ", sentence.reads().stream().map(st -> Turtle.key(keys, st)).toList())).append("\"")
                .append(" title=\"").append(esc(title)).append("\">")
                .append(sentence.html()).append("</").append(tag).append(">");
    }

    // The sources of a statement: those of its RDF 1.2 annotations, and those of its subject when the
    // subject is a blank node (a column, a sort key, an access rule, a property shape).
    Set<Resource> sources(Statement statement) {
        var result = new LinkedHashSet<Resource>();
        for (var reifier : Turtle.reifiers(model, statement)) result.addAll(sources(reifier));
        if (statement.getSubject().isAnon()) result.addAll(sources(statement.getSubject()));
        return result;
    }

    Set<Resource> sources(Resource subject) {
        var result = new LinkedHashSet<Resource>();
        subject.listProperties(DERIVED).forEach(s -> {
            if (isSource(s.getResource())) result.add(s.getResource());
        });
        return result;
    }

    private List<Statement> statements(Resource subject, Property property) {
        return subject.listProperties(property).toList().stream()
                .sorted(Comparator.comparing(s -> s.getObject().toString())).toList();
    }

    void view(Resource view, Map<Resource, Set<Resource>> entities, Side side) {
        side.wholeParts.add(view);
        var entity = view.getPropertyResourceValue(Vocabulary.SHOWS);
        var used = entities.computeIfAbsent(entity, e -> new LinkedHashSet<>());
        var one = noun(entity);
        var all = plural(one);
        var actors = resources(view, Vocabulary.ACTOR);
        var sentences = new ArrayList<Sentence>();

        sentences.add(new Sentence("Only a signed-in account with the role " + roles(actors) + " can open the view «"
                + esc(label(view)) + "».", statements(view, Vocabulary.ACTOR)));
        for (var role : actors) sentences.add(access(entity, role, all));
        Optional.ofNullable(view.getProperty(Vocabulary.IN_STATE)).ifPresent(state ->
                sentences.add(new Sentence("The view shows only the " + all + " in the state «" + esc(label(state.getResource())) + "».", List.of(state))));

        var columnNodes = list(view, Vocabulary.COLUMN).stream().map(RDFNode::asResource).toList();
        var columns = columnNodes.stream().map(c -> column(c, used)).toList();
        var columnReads = new ArrayList<Statement>(statements(view, Vocabulary.COLUMN));
        columnNodes.forEach(c -> columnReads.add(c.getProperty(Vocabulary.SH_PATH)));
        sentences.add(new Sentence("Each row of the view shows one " + one + ". The row shows these values, in this sequence: "
                + series(columns, "and") + ".", columnReads));

        var search = list(view, Vocabulary.SEARCH_ON);
        if (!search.isEmpty()) {
            var searchReads = statements(view, Vocabulary.SEARCH_ON);
            var names = search.stream().map(path -> "the " + lower(pathName(path, used))).toList();
            sentences.add(new Sentence("The user can enter a search text. The view ignores the spaces at the start and at the end of the search text.", searchReads));
            sentences.add(new Sentence("If the search text is then empty, the view shows all the " + all + " that the account can see.", searchReads));
            sentences.add(new Sentence("If not, the view shows only the " + all + " for which " + series(names, "or")
                    + " contains the search text. For this comparison, an upper-case letter and its lower-case letter are equal.", searchReads));
        }

        sentences.addAll(order(view, used, all));

        var empty = string(view, Vocabulary.EMPTY_TEXT);
        var noMatch = Optional.ofNullable(view.getProperty(Vocabulary.NO_MATCH_TEXT));
        sentences.add(new Sentence("If the account can see no " + one + ", the view shows the text “" + esc(empty) + "” instead of the rows.",
                statements(view, Vocabulary.EMPTY_TEXT)));
        if (!search.isEmpty())
            sentences.add(new Sentence("If the account can see one or more " + all + ", but no " + one
                    + " agrees with the search text, the view shows the text “" + esc(noMatch.map(s -> s.getString()).orElse(empty))
                    + "” instead of the rows.", noMatch.map(List::of).orElseGet(() -> statements(view, Vocabulary.EMPTY_TEXT))));

        for (var offer : statements(view, Vocabulary.ROW_ACTION)) {
            var action = offer.getResource();
            var doers = resources(action, Vocabulary.ACTOR).stream().filter(actors::contains).toList();
            sentences.add(new Sentence("On each row, the view offers the action «" + esc(label(action)) + "» for the " + one
                    + " of the row, but only to an account with the role " + roles(doers) + ".", List.of(offer)));
        }
        for (var offer : statements(view, Vocabulary.VIEW_ACTION)) {
            var action = offer.getResource();
            var doers = resources(action, Vocabulary.ACTOR).stream().filter(actors::contains).toList();
            sentences.add(new Sentence("The view offers the action «" + esc(label(action)) + "», which is not for one row, only to an account with the role "
                    + roles(doers) + ".", List.of(offer)));
        }

        side.html.append("<h3>View «").append(esc(label(view))).append("»</h3><ol>");
        sentences.forEach(sentence -> say(side, "li", sentence));
        side.html.append("</ol>");
        decisions(view, side);
    }

    // Who sees which rows: app:readableBy of the entity, for one role.
    Sentence access(Resource entity, Resource role, String all) {
        var holders = new ArrayList<Resource>(List.of(entity));
        holders.addAll(model.listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, entity).toList());
        var rules = holders.stream()
                .flatMap(h -> h.listProperties(Vocabulary.READABLE_BY).toList().stream())
                .map(s -> s.getResource())
                .filter(rule -> role.equals(rule.getPropertyResourceValue(Vocabulary.ROLE)))
                .toList();
        var reads = rules.stream().flatMap(rule -> rule.listProperties().toList().stream()).toList();
        var who = "For an account with the role " + roleName(role) + ", the view shows ";
        if (rules.isEmpty()) return new Sentence(who + "no " + all + ".", reads);
        if (rules.stream().anyMatch(rule -> !rule.hasProperty(Vocabulary.WHEN))) return new Sentence(who + "all the " + all + ".", reads);
        return new Sentence(who + "only the " + all + " for which this condition is true: <span class=\"open\">not yet as text: <code>"
                + esc(rules.getFirst().getPropertyResourceValue(Vocabulary.WHEN).getProperty(Vocabulary.SH_ASK).getString())
                + "</code></span>", reads);
    }

    List<Sentence> order(Resource view, Set<Resource> used, String all) {
        var keys = list(view, Vocabulary.ORDER_BY).stream().map(RDFNode::asResource).toList();
        if (keys.isEmpty()) return List.of(new Sentence("The sequence of the rows is not specified.", List.of()));
        var sentences = new ArrayList<Sentence>();
        var caseless = new ArrayList<String>();
        var caselessReads = new ArrayList<Statement>();
        var texts = false;
        for (int i = 0; i < keys.size(); i++) {
            var key = keys.get(i);
            var pathStatement = key.getProperty(Vocabulary.SH_PATH);
            var path = pathStatement.getObject();
            var name = "the " + lower(pathName(path, used));
            var datatype = datatype(path);
            var direction = direction(datatype, key.hasLiteral(Vocabulary.DESCENDING, true));
            texts |= datatype.equals(SH_STRING);
            if (key.hasLiteral(Vocabulary.IGNORE_CASE, true)) {
                caseless.add(name);
                caselessReads.add(key.getProperty(Vocabulary.IGNORE_CASE));
            }
            if (i == 0) sentences.add(new Sentence("The view sorts the rows by " + name + ", " + direction + ".", List.of(pathStatement)));
            else {
                var before = keys.subList(0, i).stream()
                        .map(k -> "the " + lower(pathName(k.getProperty(Vocabulary.SH_PATH).getObject(), used))).toList();
                sentences.add(new Sentence("If two or more rows have the same " + series(before.stream().map(b -> b.substring(4)).toList(), "and")
                        + ", the view sorts them by " + name + ", " + direction + ".", List.of(pathStatement)));
            }
        }
        if (!caseless.isEmpty())
            sentences.add(new Sentence("For " + series(caseless, "and") + ", the view does not compare upper-case and lower-case letters: two texts that are different only in upper-case and lower-case letters are the same.", caselessReads));
        if (texts) sentences.add(collation());
        return sentences;
    }

    // The rule for the order of texts, from the vocabulary's meaning of app:collation.
    Sentence collation() {
        var statements = model.listStatements(null, Vocabulary.COLLATION, (RDFNode) null).toList();
        var collation = statements.isEmpty() ? null : statements.getFirst().getResource();
        if (collation == null) return new Sentence("The view compares texts by the numbers of their Unicode characters.", List.of());
        if (collation.equals(Vocabulary.UNICODE_ROOT))
            return new Sentence("The view compares texts by the Unicode root collation (CLDR root, ICU locale “und”): first it compares the letters without their accents, then the accents, then upper-case and lower-case letters. Thus “Ö” comes between “O” and “P”.", statements);
        return new Sentence("<span class=\"open\">not yet as text: the collation " + esc(collation.getURI()) + "</span>", statements);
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
    void decisions(Resource part, Side side) {
        var derived = part.listProperties(DERIVED).toList();
        var sources = derived.stream().map(s -> s.getResource()).collect(Collectors.toSet());
        for (var statement : derived.stream().filter(s -> s.getResource().hasProperty(RDF.type, INTERPRETATION))
                .sorted(Comparator.comparing(s -> s.getResource().getURI())).toList()) {
            var interpretation = statement.getResource();
            var accepted = Optional.ofNullable(interpretation.getProperty(ACCEPTED_ON)).map(s -> s.getString());
            say(side, "p", new Sentence("This view uses the interpretation «" + esc(label(interpretation)) + "». "
                    + accepted.map(d -> "A person accepted it on " + d + ".").orElse("No person has accepted it yet."),
                    List.of(statement), sources(interpretation)));
        }
        var open = model.listSubjectsWithProperty(RDF.type, OPEN_POINT).toList().stream()
                .filter(point -> point.listProperties(DERIVED).toList().stream().anyMatch(s -> sources.contains(s.getResource())))
                .sorted(BY_IRI).toList();
        for (var point : open)
            say(side, "p", new Sentence("Not decided in the model: «" + esc(label(point)) + "».", List.of(), sources(point)));
        var cited = sources.stream().filter(this::isSource).map(this::shortLabel).sorted().toList();
        side.html.append("<p class=\"sources\">All sources of the view: ").append(esc(String.join("; ", cited))).append("</p>");
    }

    static final Comparator<Resource> BY_IRI = Comparator.comparing(Resource::getURI);

    // The values of an entity that the text above uses, from the shapes of its properties.
    void entity(Resource entity, Set<Resource> used, Side side) {
        var one = noun(entity);
        side.html.append("<h3>Values of a ").append(one).append("</h3><ol>");
        for (var property : used) {
            var name = "«" + esc(propertyName(property)) + "»";
            var sentences = new ArrayList<String>();
            var reads = new ArrayList<Statement>();
            // The shape with a datatype first, a uniqueness shape after it.
            var own = shapes(property).stream().filter(shape -> entity.equals(owner(shape)))
                    .sorted(Comparator.comparing((Resource shape) -> shape.hasProperty(UNIQUE))).toList();
            for (var shape : own) {
                reads.addAll(shape.listProperties().toList().stream().filter(s -> !s.getPredicate().equals(DERIVED)).toList());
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
            if (sentences.isEmpty()) continue;
            say(side, "li", new Sentence(String.join(" ", sentences), reads));
        }
        side.html.append("</ol>");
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
        if (url.startsWith("file:")) return Optional.of(Path.of(java.net.URI.create(url)));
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
        return markdown(text, block -> "");
    }

    // The same, with attributes for each block (a paragraph, a list item, a heading) from its text.
    static String markdown(String text, Function<String, String> attributes) {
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
                    html.append("<p").append(attributes.apply(String.join(" ", paragraph))).append(">")
                            .append(String.join("<br>", paragraph.stream().map(Prose::inline).toList())).append("</p>");
                    paragraph.clear();
                }
                if (list != null && !list.equals(kind)) {
                    html.append("</").append(list).append(">");
                    list = null;
                }
            }
            if (heading.matches()) {
                var level = Math.min(heading.group(1).length() + 2, 6);
                html.append("<h").append(level).append(attributes.apply(heading.group(2))).append(">").append(inline(heading.group(2))).append("</h").append(level).append(">");
            } else if (kind != null) {
                if (list == null) html.append("<").append(list = kind).append(">");
                var item = (bullet.matches() ? bullet : number).group(1);
                html.append("<li").append(attributes.apply(item)).append(">").append(inline(item)).append("</li>");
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

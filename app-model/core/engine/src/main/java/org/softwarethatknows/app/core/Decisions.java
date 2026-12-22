package org.softwarethatknows.app.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

/**
 * The decisions of a model for a person to review: the interpretations (decisions that the
 * sources do not make), and the open points (questions that nothing in the model decides). For
 * each: what it says, the readings not taken, the sources it reads, the parts of the model that
 * use it, and whether a person accepted it.
 *
 * <p>Usage: {@code Decisions <output.html> <model.ttl>...}
 */
public final class Decisions {

    static final String PROV = "http://www.w3.org/ns/prov#";
    static final Property DERIVED = ResourceFactory.createProperty(PROV, "wasDerivedFrom");
    static final Property VALUE = ResourceFactory.createProperty(PROV, "value");
    static final Property QUOTED_FROM = ResourceFactory.createProperty(PROV, "wasQuotedFrom");
    static final Property AT_LOCATION = ResourceFactory.createProperty(PROV, "atLocation");
    static final Resource INTERPRETATION = ResourceFactory.createResource(Vocabulary.APP + "Interpretation");
    static final Resource OPEN_POINT = ResourceFactory.createResource(Vocabulary.APP + "OpenPoint");
    static final Property ALTERNATIVE = ResourceFactory.createProperty(Vocabulary.APP, "alternative");
    static final Property ACCEPTED_ON = ResourceFactory.createProperty(Vocabulary.APP, "acceptedOn");

    private final Model model;

    Decisions(Model model) {
        this.model = model;
    }

    public static void main(String[] args) throws IOException {
        var model = ModelFactory.createDefaultModel();
        for (var file : List.of(args).subList(1, args.length)) RDFDataMgr.read(model, file);
        var output = Path.of(args[0]);
        Files.writeString(output, new Decisions(model).page());
        System.out.println("Wrote " + output);
    }

    String page() {
        var interpretations = subjects(INTERPRETATION);
        var waiting = interpretations.stream().filter(r -> !r.hasProperty(ACCEPTED_ON)).toList();
        var accepted = interpretations.stream().filter(r -> r.hasProperty(ACCEPTED_ON)).toList();
        var open = subjects(OPEN_POINT);
        var html = new StringBuilder("""
                <!DOCTYPE html>
                <html lang="en"><head><meta charset="utf-8">
                <title>Decisions of the model</title>
                <style>
                body { font: 15px/1.5 system-ui, sans-serif; margin: 2rem auto; max-width: 60rem; color: #1d1d1f; padding: 0 1rem; }
                h1 { font-size: 1.5rem; } h2 { font-size: 1.25rem; border-bottom: 1px solid #ccc; margin-top: 2.5rem; }
                .decision { border-radius: 6px; padding: .2rem 1rem .8rem; margin: 1rem 0; background: #f6f6f4; }
                .waiting { border-left: 4px solid #e0a030; } .accepted { border-left: 4px solid #3a9a5a; }
                .open { border-left: 4px solid #c04040; }
                h3 { font-size: 1.05rem; margin: .6rem 0 .3rem; } .id { color: #666; font-weight: normal; font-size: .85rem; }
                dt { font-weight: 600; font-size: .85rem; color: #444; margin-top: .5rem; } dd { margin: 0; }
                blockquote { margin: .2rem 0; padding-left: .8rem; border-left: 3px solid #bbb; color: #333; }
                .sources { font-size: .85rem; color: #555; }
                </style></head><body>
                <h1>Decisions of the model</h1>
                <p>The model must say what the documents say. Where the documents do not decide something
                that the application needs, the model makes an <b>interpretation</b> and says so. Where
                nothing decides it, the model keeps an <b>open point</b>. Review each one: accept it, correct
                it, or replace it. An interpretation is accepted when it has <code>app:acceptedOn</code>.</p>
                """);
        html.append("<p>Interpretations that wait for review: ").append(waiting.size())
                .append(". Accepted interpretations: ").append(accepted.size())
                .append(". Open points: ").append(open.size()).append(".</p>\n");
        section(html, "Interpretations that wait for review", waiting, "waiting");
        section(html, "Open points", open, "open");
        section(html, "Accepted interpretations", accepted, "accepted");
        return html.append("</body></html>\n").toString();
    }

    // A section without decisions is left out: the summary gives its count.
    void section(StringBuilder html, String title, List<Resource> decisions, String kind) {
        if (decisions.isEmpty()) return;
        html.append("<h2>").append(escape(title)).append(" (").append(decisions.size()).append(")</h2>\n");
        for (var decision : decisions) {
            html.append("<div class=\"decision ").append(kind).append("\">\n<h3>").append(escape(label(decision)))
                    .append(" <span class=\"id\">").append(escape(decision.getLocalName())).append("</span></h3>\n<dl>\n");
            text(decision, RDFS.comment).ifPresent(t -> html.append("<dt>What it says</dt><dd>").append(escape(t)).append("</dd>\n"));
            text(decision, ALTERNATIVE).ifPresent(t -> html.append("<dt>Readings not taken</dt><dd>").append(escape(t)).append("</dd>\n"));
            text(decision, ACCEPTED_ON).ifPresent(t -> html.append("<dt>Accepted on</dt><dd>").append(escape(t)).append("</dd>\n"));
            var usedBy = model.listSubjectsWithProperty(DERIVED, decision).toList().stream()
                    .filter(s -> !s.hasProperty(RDF.type, INTERPRETATION) && !s.hasProperty(RDF.type, OPEN_POINT))
                    .map(Decisions::label).sorted().distinct().toList();
            if (!usedBy.isEmpty())
                html.append("<dt>Used by</dt><dd>").append(usedBy.stream().map(Decisions::escape).collect(Collectors.joining(", "))).append("</dd>\n");
            var sources = decision.listProperties(DERIVED).toList().stream().map(s -> s.getResource())
                    .sorted(Comparator.comparing(Decisions::label)).toList();
            if (!sources.isEmpty()) {
                html.append("<dt>Sources</dt><dd class=\"sources\">\n");
                for (var source : sources) {
                    html.append("<div>").append(link(source));
                    text(source, VALUE).ifPresent(q -> html.append("<blockquote>").append(escape(q)).append("</blockquote>"));
                    html.append("</div>\n");
                }
                html.append("</dd>\n");
            }
            html.append("</dl>\n</div>\n");
        }
    }

    String link(Resource source) {
        var document = Optional.ofNullable(source.getPropertyResourceValue(QUOTED_FROM)).orElse(source);
        var location = Optional.ofNullable(document.getPropertyResourceValue(AT_LOCATION)).map(Resource::getURI);
        var text = escape(label(source));
        return location.map(l -> "<a href=\"" + escape(l) + "\">" + text + "</a>").orElse(text);
    }

    List<Resource> subjects(Resource type) {
        return model.listSubjectsWithProperty(RDF.type, type).toList().stream()
                .sorted(Comparator.comparing(Decisions::label)).toList();
    }

    static Optional<String> text(Resource resource, Property property) {
        return Optional.ofNullable(resource.getProperty(property)).map(s -> s.getObject())
                .map(o -> o.isLiteral() ? o.asLiteral().getLexicalForm() : o.toString());
    }

    static String label(RDFNode node) {
        var resource = node.asResource();
        return Optional.ofNullable(resource.getProperty(RDFS.label)).map(s -> s.getString())
                .orElse(resource.isURIResource() ? resource.getLocalName() : resource.toString());
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}

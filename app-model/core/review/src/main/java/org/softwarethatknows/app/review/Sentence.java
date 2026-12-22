package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.Html.esc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;

// A sentence: its text in HTML, the statements of the model that it was written from, and the sources
// that it has besides theirs (those of a part as a whole, of an interpretation). A sentence that says
// more than one thing also has the part of its text that a statement leads to.
record Sentence(String html, List<Statement> reads, List<Resource> extra, Map<Statement, String> because) {

    Sentence(String html, List<Statement> reads, List<Resource> extra) {
        this(html, reads, extra, Map.of());
    }

    Sentence(String html, List<Statement> reads) {
        this(html, reads, List.of());
    }

    // The place of a part that the generator cannot write as text yet.
    static String notYet(String formal) {
        return "<span class=\"open\">not yet as text: " + formal + "</span>";
    }

    static String notYet(Resource node, Property property) {
        return notYet("<code>" + esc(string(node, property).strip()) + "</code>");
    }

    String plain() {
        return plain(html);
    }

    // The text that a statement leads to.
    String plain(Statement statement) {
        return plain(because.getOrDefault(statement, html));
    }

    private static String plain(String html) {
        return html.replaceAll("<[^>]+>", "");
    }

    Set<Resource> sources() {
        var sources = new TreeSet<Resource>(Comparator.comparing(Resource::getURI));
        for (var statement : reads) sources.addAll(sources(statement));
        extra.stream().filter(Sentence::isSource).forEach(sources::add);
        return sources;
    }

    // The sources of a statement: those of its RDF 1.2 annotations, and those of its subject when the
    // subject is a blank node (a column, a sort key, an access rule, a property shape).
    static List<Resource> sources(Statement statement) {
        return carriers(statement).stream().flatMap(carrier -> sources(carrier).stream()).distinct().toList();
    }

    private static List<Resource> carriers(Statement statement) {
        var carriers = new ArrayList<>(Turtle.reifiers(statement));
        if (statement.getSubject().isAnon()) carriers.add(statement.getSubject());
        return carriers;
    }

    // The assumptions and interpretations that its statements come from.
    List<Resource> decisions() {
        return reads.stream().flatMap(statement -> carriers(statement).stream()).flatMap(carrier -> resources(carrier, WAS_DERIVED_FROM).stream())
                .filter(source -> source.hasProperty(RDF.type, ASSUMPTION) || source.hasProperty(RDF.type, INTERPRETATION)).distinct().toList();
    }

    static List<Resource> sources(Resource part) {
        return resources(part, WAS_DERIVED_FROM).stream().filter(Sentence::isSource).toList();
    }

    static boolean isSource(Resource resource) {
        return resource.hasProperty(RDF.type, SOURCE) || resource.hasProperty(RDF.type, REQUIREMENT);
    }
}

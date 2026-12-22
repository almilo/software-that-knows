package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.integer;
import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.Html.esc;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;

// The two sides of one requirement on the page: the HTML of its generated text, the sources that its
// sentences cite, and the statements that they were written from, under the subject that the Turtle
// shows them in.
final class Side {

    final Resource requirement;
    final StringBuilder html = new StringBuilder();
    final Set<Resource> cited = new LinkedHashSet<>();
    final Map<Resource, Set<Statement>> read = new LinkedHashMap<>();
    // The views and actions that stand here as a whole, and those that an earlier requirement has.
    final Set<Resource> wholeParts = new LinkedHashSet<>();
    final Set<Resource> repeatedParts = new LinkedHashSet<>();

    Side(Resource requirement) {
        this.requirement = requirement;
    }

    // The place of a requirement on the page.
    static String anchor(Resource requirement) {
        return "r-" + requirement.getLocalName();
    }

    static String link(Resource requirement) {
        return "<a href=\"#" + anchor(requirement) + "\">" + esc(label(requirement)) + "</a>";
    }

    // The id of a source on the page.
    static String id(Resource source) {
        return "s-" + source.getLocalName();
    }

    // The parts derived from a requirement: named parts, and the property shapes, constraints and rules
    // of a shape. Not the smaller nodes that carry their own sources (a column, an access rule, an
    // annotation): the sentences of their part show those.
    static List<Resource> parts(Resource requirement) {
        var model = requirement.getModel();
        return subjects(model, WAS_DERIVED_FROM, requirement)
                .filter(s -> !s.hasProperty(RDF.type, INTERPRETATION) && !s.hasProperty(RDF.type, OPEN_POINT))
                .filter(s -> s.isURIResource() || model.contains(null, SH_PROPERTY, s) || model.contains(null, SH_SPARQL, s))
                .sorted(Comparator.comparing((Resource s) -> s.isAnon())
                        .thenComparing(s -> s.isAnon() ? Turtle.top(s).getURI() : s.getURI())
                        .thenComparing(s -> integer(s, SH_ORDER).orElse(Integer.MAX_VALUE))
                        .thenComparing(s -> String.valueOf(s.getPropertyResourceValue(SH_PATH))))
                .toList();
    }

    // Every source of every part here, except of the parts that the page has already, then those that
    // the sentences cite.
    Set<Resource> sources() {
        var sources = new LinkedHashSet<Resource>();
        parts(requirement).stream().filter(part -> !repeatedParts.contains(part)).forEach(part -> sources.addAll(Sentence.sources(part)));
        sources.addAll(cited);
        return sources;
    }
}

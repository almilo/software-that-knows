package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.Html.esc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;

// The left side of the page: the requirement, and the documents or passages that its parts are derived from.
final class Originals {

    private final Model model;
    private final Path sourceRoot;
    // The requirement that each document is under, as a whole: a document is on the page once.
    private final Map<Resource, Resource> places = new LinkedHashMap<>();
    // Each source on the page, with its requirement.
    final Map<Resource, Resource> onPage = new LinkedHashMap<>();
    // The quotes that are not in their documents.
    final Set<String> missingQuotes = new LinkedHashSet<>();

    Originals(Model model, Path sourceRoot, List<Side> sides) {
        this.model = model;
        this.sourceRoot = sourceRoot;
        // A document is under the requirement that quotes the most passages of it (of two with the same
        // number, the first).
        var most = new LinkedHashMap<Resource, Integer>();
        for (var side : sides)
            passages(side).forEach((document, passages) -> {
                if (passages.size() <= most.getOrDefault(document, 0)) return;
                most.put(document, passages.size());
                places.put(document, side.requirement);
            });
    }

    String html(Side side) {
        onPage.putIfAbsent(side.requirement, side.requirement);
        var html = new StringBuilder("<h3>Requirement</h3>").append(passage(side.requirement, side));
        passages(side).forEach((document, passages) -> {
            passages.forEach(source -> onPage.putIfAbsent(source, side.requirement));
            html.append("<h3>").append(esc(label(document))).append("</h3>");
            var text = file(document).filter(Files::exists).map(Originals::read);
            text.ifPresent(t -> passages.forEach(source -> checkQuote(source, t)));
            var whole = text.isPresent() && describesAUseCase(document);
            var here = side.requirement.equals(places.get(document));
            if (whole && here)
                html.append("<p class=\"sources\">The whole document; the passages that the knowledge model quotes are underlined.</p>")
                        .append(Markdown.html(text.get(), block -> marks(block, passages, side)));
            else {
                if (whole)
                    html.append("<p class=\"sources\">The whole document is under ").append(Side.link(places.get(document))).append(".</p>");
                if (text.isEmpty()) html.append(link(document));
                for (var source : passages)
                    html.append("<h4>").append(esc(label(source))).append("</h4>").append(passage(source, side));
            }
        });
        return html.toString();
    }

    // The way to a document that the page cannot show.
    private static String link(Resource document) {
        return resource(document, AT_LOCATION).map(Resource::getURI).filter(url -> url.startsWith("https:"))
                .map(url -> "<p class=\"sources\">Only the quoted passages. <a href=\"" + esc(url) + "\" target=\"_blank\" rel=\"noopener\">Open the whole document</a></p>").orElse("");
    }

    // A term of the original glossary. It can stand beside more than one part: the first is its place.
    String term(Resource term, Side side) {
        var first = onPage.putIfAbsent(term, term) == null;
        file(term.getPropertyResourceValue(WAS_QUOTED_FROM)).filter(Files::exists).map(Originals::read).ifPresent(text -> checkQuote(term, text));
        return "<div" + (first ? " id=\"" + Side.anchor(term) + "\"" : "") + ">" + passage(term, side) + "</div>";
    }

    // The passages beside a side, by their documents. A term that no sentence of the side uses is in the
    // domain glossary of the page.
    private Map<Resource, List<Resource>> passages(Side side) {
        return side.sources().stream()
                .filter(s -> !s.equals(side.requirement) && s.hasProperty(VALUE) && s.hasProperty(WAS_QUOTED_FROM))
                .filter(s -> side.cited.contains(s) || !s.getPropertyResourceValue(WAS_QUOTED_FROM).hasProperty(RDF.type, GLOSSARY))
                .collect(Collectors.groupingBy(s -> s.getPropertyResourceValue(WAS_QUOTED_FROM), LinkedHashMap::new, Collectors.toList()));
    }

    // The document of one use case: its name starts with the id of the use case.
    private boolean describesAUseCase(Resource document) {
        return subjects(model, RDF.type, USE_CASE).anyMatch(useCase -> label(document).startsWith(string(useCase, ID) + " "));
    }

    // A passage of one source: marked with its id, pale if no sentence cites it.
    private String passage(Resource source, Side side) {
        var cited = side.cited.contains(source);
        var classes = Stream.of(cited ? "" : "uncited", missingQuotes.contains(label(source)) ? "missing" : "")
                .filter(name -> !name.isEmpty()).collect(Collectors.joining(" "));
        return "<blockquote data-src=\"" + Side.id(source) + "\"" + (classes.isEmpty() ? "" : " class=\"" + classes + "\"")
                + " title=\"" + esc(label(source)) + (cited ? "" : " (no sentence uses it)") + "\">" + esc(string(source, VALUE)) + "</blockquote>";
    }

    // The attributes of a block of a whole document: the sources whose quotes it is a part of.
    private static String marks(String block, List<Resource> sources, Side side) {
        var marked = sources.stream().filter(source -> Quotes.partOf(block, Quotes.fragments(string(source, VALUE)))).toList();
        if (marked.isEmpty()) return "";
        return " data-src=\"" + marked.stream().map(Side::id).collect(Collectors.joining(" ")) + "\""
                + (marked.stream().anyMatch(side.cited::contains) ? "" : " class=\"uncited\"")
                + " title=\"" + marked.stream().map(source -> esc(label(source))).collect(Collectors.joining("; ")) + "\"";
    }

    private void checkQuote(Resource source, String document) {
        if (!Quotes.found(document, string(source, VALUE))) missingQuotes.add(label(source));
    }

    // The file of a document in the checkout of the documents.
    private Optional<Path> file(Resource document) {
        return resource(document, AT_LOCATION).map(Resource::getURI).flatMap(url -> {
            if (url.startsWith("file:")) return Optional.of(Path.of(URI.create(url)));
            var matcher = Pattern.compile("/blob/[0-9a-f]+/(.*)$").matcher(url);
            return matcher.find() ? Optional.of(sourceRoot.resolve(matcher.group(1))) : Optional.empty();
        });
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

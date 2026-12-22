package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Rdf;

// The workbench of a review: one page with three linked views.
// - Spec: does the model say what the original spec says? For each requirement, the original text is
//   beside a text generated from the model.
// - Acceptance: is each requirement and each decision correct for the domain?
// - Glossaries: what do the terms of the domain mean, and what do the terms of the model do?
//
// The generated text comes only from the vocabulary's terms, the names (rdfs:label, sh:name) and the
// values of the model. It never takes over a hand-written rdfs:comment or sh:description: those would
// only repeat a text, and the comparison would prove nothing. A construct that this generator cannot
// yet write as text is shown in its formal form, marked "not yet as text".
//
// Usage: Workbench <output.html> <source root> <data.ttl> <scenarios.ttl> <answers.ttl> <id>... -- <model.ttl>...
//   source root: a checkout of the documents at the commit the sources name.
//   answers.ttl: the answers of the acceptance. The file does not have to exist.
//   id: a requirement (FR-001), or a use case (UC-001): the requirements that its view and its
//   actions come from.
//   model.ttl: the vocabulary, the model of the domain and the decisions of the stack.
public final class Workbench {

    private static final String PAGE = """
            <!DOCTYPE html>
            <html lang="en"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Review workbench</title>
            <style>
            %s</style></head><body>
            <header>
            <h1>%s</h1>
            <nav><a href="#spec">Spec</a> <a href="#acceptance">Acceptance</a> <a href="#glossaries">Glossaries</a></nav>
            <div data-in="spec"><div class="about"><p>Purpose: to check the extraction: does the knowledge model say what the original spec, its source, says?</p>
            <p><span id="basis" title="Sentences that come from a decision that is not confirmed"></span> · <a href="#findings">Open findings (%d)</a></p></div>
            <div class="controls compared"><p><span class="label">Compare</span> <button data-mode="docs" class="active">Original spec</button>
            <button data-mode="turtle">Knowledge model</button></p> <p>with <b class="stage">Generated spec</b></p></div></div>
            <div data-in="acceptance" hidden><div class="about"><p>Purpose: to make sure that the application does what its users need.</p>
            <p><span id="progress" role="status"></span> <span id="done"><i></i></span></p></div>
            <div class="controls" id="filters" role="group" aria-label="Show the items in one state"><span class="label">Show</span></div></div>
            <div data-in="glossaries" hidden><div class="about"><p>Purpose: to look up the meaning of a term.</p></div>
            <div class="controls" id="glossary-parts"><span class="label">Show</span> <a href="#glossary">Domain glossary</a> <a href="#modeling-glossary">Modeling glossary</a></div></div>
            </header>
            <main>
            <div id="spec" data-in="spec">
            %s</div>
            <div id="acceptance" data-in="acceptance" hidden>
            %s</div>
            <div id="glossaries" data-in="glossaries" hidden>
            %s</div>
            </main>
            <div id="bar" hidden></div>
            <script>
            %s</script></body></html>
            """;

    private Workbench() {}

    public static void main(String[] args) throws IOException {
        var all = List.of(args);
        var split = all.indexOf("--");
        var model = Rdf.read(all.subList(split + 1, all.size()));
        var ids = all.subList(5, split);
        List<Resource> requirements;
        try {
            requirements = requirements(model, ids);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        var answers = Path.of(args[4]);
        var comparison = new Comparison(model, Path.of(args[1]), requirements);
        var acceptance = new Acceptance(model, Rdf.read(List.of(args[2])), Rdf.read(List.of(args[3])),
                Files.exists(answers) ? Rdf.read(List.of(args[4])) : ModelFactory.createDefaultModel(), comparison);
        Files.writeString(Path.of(args[0]), html(model, acceptance, comparison, answers.getFileName().toString()));
        System.out.println("The page shows " + requirements.size() + " requirements: "
                + requirements.stream().map(r -> string(r, ID)).collect(Collectors.joining(" ")));
        if (!comparison.unsourced().isEmpty())
            System.out.println("Sentences without a source of their own: " + comparison.unsourced().size() + " (a dotted red line on the page)");
        if (!comparison.missingQuotes().isEmpty())
            System.out.println("Quotes that are not in their documents: " + String.join("; ", comparison.missingQuotes()));
        System.out.println(acceptance.summary());
    }

    static String html(Model model, Acceptance acceptance, Comparison comparison, String answers) {
        return PAGE.formatted(joined("css"), subjects(model, OWL.imports, null).findFirst().map(Rdf::label).map(Html::esc).orElse(""),
                comparison.findings(), comparison.html(), acceptance.html(answers), comparison.glossaries(), joined("js"));
    }

    // The styles or the scripts. The script of the workbench is the last one: it opens the first view.
    private static String joined(String type) {
        return Stream.of("acceptance", "comparison", "workbench").map(name -> Html.resource(name + "." + type)).collect(Collectors.joining());
    }

    // The requirements that the ids name: a requirement names itself; a use case names the
    // requirements that its view and its actions come from. In the order of the ids, without repeats.
    static List<Resource> requirements(Model model, List<String> ids) {
        return ids.stream().flatMap(id -> withId(model, REQUIREMENT, id).map(Stream::of)
                .or(() -> withId(model, USE_CASE, id).map(Workbench::ofUseCase))
                .orElseThrow(() -> new IllegalArgumentException("No requirement and no use case has the id " + id + ".\n"
                        + "Requirements: " + ids(model, REQUIREMENT) + "\nUse cases: " + ids(model, USE_CASE))))
                .distinct().toList();
    }

    private static Stream<Resource> ofUseCase(Resource useCase) {
        return Stream.of(USE_CASE_VIEW, USE_CASE_ACTION).flatMap(term -> resources(useCase, term).stream())
                .flatMap(part -> resources(part, WAS_DERIVED_FROM).stream())
                .filter(source -> source.hasProperty(RDF.type, REQUIREMENT))
                .sorted(Comparator.comparing(requirement -> string(requirement, ID)));
    }

    private static Optional<Resource> withId(Model model, Resource kind, String id) {
        return subjects(model, RDF.type, kind).filter(s -> string(s, ID).equals(id)).findFirst();
    }

    private static String ids(Model model, Resource kind) {
        return subjects(model, RDF.type, kind).map(s -> string(s, ID)).sorted().collect(Collectors.joining(" "));
    }
}

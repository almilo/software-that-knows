package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.Html.esc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.Scenarios;

// The view of the acceptance. The application works already; the people who know the domain decide if it
// is the right one. Each requirement and each decision is an item: what it says, the other possible
// answers, examples to repeat in the application, and what the application does. A person confirms the
// item, asks a question, or requests a change. The states of an item are in acceptance.js.
//
// The answers are a file beside the model (app:Answer). An answer holds for the content that the person
// saw: its digest (app:seen) is in the answer, and the item needs a new review when it differs.
final class Acceptance {

    private final Model model;
    private final Model answers;
    private final List<Example> examples;
    private final Comparison comparison;
    private final StringBuilder html = new StringBuilder();
    private final List<String> waiting = new ArrayList<>();
    private final Set<Resource> shown = new HashSet<>();
    private int confirmed;

    Acceptance(Model model, Model data, Model scenarios, Model answers, Comparison comparison) {
        this.model = model;
        this.answers = answers;
        var knowledge = new Knowledge(model);
        this.examples = Scenarios.load(knowledge, scenarios).stream().map(scenario -> new Example(knowledge, data, scenario)).toList();
        this.comparison = comparison;
        section("Requirements", "What the application must do, as the original spec says it.", comparison.sides(), this::requirement);
        section("Assumptions of the original spec", "Questions that the original spec answers only provisionally. A person who knows the domain has to confirm or correct each answer.",
                ofType(ASSUMPTION), this::decision);
        section("Decisions of the knowledge model", "Details that the original spec does not decide. The knowledge model decides them, or leaves them open.",
                Stream.of(INTERPRETATION, OPEN_POINT).flatMap(type -> ofType(type).stream()).toList(), this::decision);
        section("Decisions of the technology", "How the screens work and how the code applies the rules. These decisions are the same for each application on this technology.",
                ofType(STACK_DECISION), this::decision);
    }

    // The place of an item. The comparison links to it, and shows its state there (acceptance.js).
    private static String place(Resource item) {
        return "a-" + item.getLocalName();
    }

    static String link(Resource item) {
        return "<a href=\"#" + place(item) + "\">" + Names.quoted(label(item)) + "</a>";
    }

    static String state(Resource item) {
        return state(item, "");
    }

    // The state with the name of the decision before it.
    static String namedState(Resource decision) {
        return state(decision, " data-name=\"" + decision.getLocalName() + "\"");
    }

    private static String state(Resource item, String name) {
        return " <a class=\"status\" href=\"#" + place(item) + "\" title=\"" + esc(label(item)) + "\"" + name + "></a>";
    }

    String html(String file) {
        return """
            <p>The tests show that the application works. They cannot show that each requirement and each decision is correct for the
            domain: this needs a review by a person who knows the domain. Each item has what the review needs: the text, the other
            possible answers, and examples to repeat in the application.</p>
            <details class="legend"><summary>Legend: the states of an item</summary><table id="states"></table></details>
            <p><label>Reviewer <input id="by" autocomplete="name"></label> <span class="note">The name is recorded with each result, so that
            each decision has a known origin.</span></p>
            %s
            <p id="none" hidden>No item is in this state.</p>
            <section id="send"><h2>Review results</h2>
            <p>The results are in this browser only. They become part of the project when they are in the file <code>%s</code>, beside the
            knowledge model: then the history is in Git, and each reviewer sees the same state.</p>
            <p><button id="copy">Copy the results</button> <a id="save" download="%s" hidden>Save as a file</a></p>
            <details><summary>Content of the file</summary><pre id="answers"></pre></details>%s</section>
                """.formatted(html, esc(file), esc(file), elsewhere());
    }

    String summary() {
        return confirmed + " of " + shown.size() + " items are confirmed." + waiting.stream().map(line -> "\n  " + line).collect(Collectors.joining());
    }

    // The answers about items that this page does not show, such as the decisions of another technology: the
    // results keep them.
    private String elsewhere() {
        return answers.listSubjectsWithProperty(ABOUT).toList().stream().filter(answer -> !shown.contains(answer.getPropertyResourceValue(ABOUT)))
                .sorted(Comparator.comparing(answer -> answer.getPropertyResourceValue(ABOUT).getURI()))
                .map(answer -> "<i class=\"elsewhere\" data-item=\"" + esc(answer.getPropertyResourceValue(ABOUT).getURI()) + "\"" + data(answer) + "></i>")
                .collect(Collectors.joining());
    }

    private static String data(Resource answer) {
        return Map.of("answer", ANSWER, "text", RDFS.comment, "by", BY, "on", ON, "seen", SEEN, "reply", REPLY).entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> " data-" + e.getKey() + "=\"" + esc(string(answer, e.getValue())) + "\"").collect(Collectors.joining());
    }

    private <T> void section(String title, String text, List<T> all, Consumer<T> item) {
        if (all.isEmpty()) return;
        html.append("<section><h2>").append(title).append(" <small></small></h2><p>").append(text).append("</p>\n");
        all.forEach(item);
        html.append("</section>\n");
    }

    private List<Resource> ofType(Resource type) {
        return subjects(model, RDF.type, type).sorted(Comparator.comparing(Rdf::label)).toList();
    }

    private void requirement(Side side) {
        item(side.requirement, part("Original text", "<blockquote>" + esc(string(side.requirement, VALUE)) + "</blockquote>")
                        + "<p>" + toComparison(Side.anchor(side.requirement), "Compare the original spec with the generated spec") + "</p>",
                examples(side.requirement) + "<details class=\"text\"><summary>All rules of the application for this requirement</summary>"
                        + withoutLinks(side.html.toString()) + "</details>");
    }

    private void decision(Resource decision) {
        var said = new LinkedHashMap<String, String>();
        for (int i = 0; i < comparison.said().size(); i++)
            if (comparison.said().get(i).decisions().contains(decision)) said.putIfAbsent(comparison.said().get(i).html(), "n-" + (i + 1));
        item(decision, part("Decision", "<p>" + esc(text(decision, VALUE).or(() -> text(decision, RDFS.comment)).orElse("")) + "</p>")
                        + text(decision, ALTERNATIVE).map(other -> part("Other possible answers", "<p>" + esc(other) + "</p>")).orElse(""),
                (said.isEmpty() ? "" : part("Rules of the application", "<ul>" + said.entrySet().stream()
                        .map(rule -> "<li>" + rule.getKey() + " " + toComparison(rule.getValue(), "Compare") + "</li>").collect(Collectors.joining()) + "</ul>"))
                        + examples(decision));
    }

    private static String toComparison(String place, String text) {
        return "<a class=\"to\" href=\"#" + place + "\">" + text + "</a>";
    }

    private String examples(Resource item) {
        var shown = examples.stream().filter(example -> example.shows(item)).map(Example::html).toList();
        return shown.isEmpty() ? "" : part("Examples to repeat in the application", String.join("", shown));
    }

    private static String part(String title, String html) {
        return "<h3>" + title + "</h3>" + html;
    }

    // The sentences of the comparison without their marks: here nothing is on the other side.
    private static String withoutLinks(String html) {
        return html.replaceAll(" (?:id|class|data-src|data-t|title)=\"[^\"]*\"", "").replaceAll("</?(?:a|span)(?: [^>]*)?>", "").replace("h3>", "h4>");
    }

    private void item(Resource item, String left, String right) {
        var seen = digest(label(item) + left + right);
        var answer = subjects(answers, ABOUT, item).findFirst();
        shown.add(item);
        answer.ifPresent(a -> {
            var state = stateOf(a, seen);
            if (state.equals("confirmed")) confirmed++; else waiting.add(label(item) + ": " + state);
        });
        html.append("<details class=\"item\" id=\"").append(place(item)).append("\" data-item=\"").append(esc(item.getURI()))
                .append("\" data-now=\"").append(seen).append("\"");
        answer.ifPresent(a -> html.append(data(a)));
        html.append("><summary>").append(esc(label(item))).append(" <span class=\"status\"></span></summary>\n<div class=\"content\"><div class=\"pair\"><div class=\"left\">")
                .append(left).append("</div><div class=\"generated\">")
                .append(right.isEmpty() ? part("Examples to repeat in the application", "<p class=\"note\">No rule and no example shows this item: its text is the only basis of the review.</p>") : right)
                .append("</div></div></div></details>\n");
    }

    // The state of an item with an answer, as in acceptance.js.
    private static String stateOf(Resource answer, String seen) {
        if (!string(answer, SEEN).equals(seen)) return "changed after review";
        var kind = string(answer, ANSWER);
        if (kind.equals("confirm")) return "confirmed";
        if (!string(answer, REPLY).isEmpty()) return "reply received";
        return (kind.equals("question") ? "awaiting answer: " : "awaiting change: ") + string(answer, RDFS.comment);
    }

    // The digest of what an item says: the titles of its parts, the links and the layout are not in it.
    private static String digest(String html) {
        var text = html.replaceAll("<h3>.*?</h3>|<a class=\"to\".*?</a>|<summary>.*?</summary>|<[^>]*>", " ").replaceAll("\\s+", " ");
        try {
            var bytes = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

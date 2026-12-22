package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.Html.esc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.apache.jena.vocabulary.SKOS;
import org.softwarethatknows.app.review.GlossaryTable.Cell;

// Statements of a model as Turtle, in HTML: each statement is one line in a <span data-t="key">, so
// that a page can highlight the statements a sentence was written from. Blank nodes are written in
// place ([ ... ]), lists as ( ... ), and the RDF 1.2 annotations of a statement after it ({| ... |}).
// It is not the file: the order of the lines is the order of the predicates, and comments are lost.
final class Turtle {

    private final Model model;
    private final Map<Statement, String> keys = new HashMap<>();
    // The terms of the vocabulary and of SHACL on the page, each with its explanation for a reviewer.
    private final Map<String, String> explained = new HashMap<>();

    Turtle(Model model) {
        this.model = model;
    }

    // The key of a statement on the page: the same statement has the same key everywhere.
    String key(Statement statement) {
        return keys.computeIfAbsent(statement, s -> "t" + (keys.size() + 1));
    }

    // The statements that the sentences of a side were written from, under their subjects. A whole
    // part (a view, an action) shows all its statements; another subject (a shape) only the branches
    // that lead to a statement a sentence read.
    String html(Side side) {
        var html = new StringBuilder("<p class=\"sources\">The statements of the knowledge model that the sentences on the right were written from. Green: the sources of one statement (an RDF 1.2 annotation). The list of all sources of a part leaves out those.</p>");
        side.read.forEach((top, read) -> {
            var whole = side.wholeParts.contains(top);
            var annotated = whole ? innerSources(top) : Set.<Resource>of();
            var onPath = read.stream().flatMap(statement -> upTo(statement.getSubject(), top).stream()).collect(Collectors.toSet());
            html.append(block(top, s -> !(s.getPredicate().equals(WAS_DERIVED_FROM) && annotated.contains(s.getObject()))
                    && (whole || read.contains(s) || onPath.contains(s.getObject()))));
        });
        return html.toString();
    }

    // The sources that the statements of a part name: in their annotations, and in the blank nodes and
    // lists below them.
    private static Set<Resource> innerSources(Resource part) {
        var result = new LinkedHashSet<Resource>();
        for (var statement : part.listProperties().toList()) {
            result.addAll(Sentence.sources(statement));
            if (statement.getObject().isAnon()) {
                result.addAll(Sentence.sources(statement.getResource()));
                result.addAll(innerSources(statement.getResource()));
            }
        }
        return result;
    }

    // The subject that the Turtle shows a node in: the named resource above its blank nodes, or the
    // subject of the statement that it annotates.
    static Resource top(Resource node) {
        return upTo(node, null).getLast();
    }

    // A node and the nodes above it: up to a named resource, or up to the given one.
    private static List<Resource> upTo(Resource node, Resource end) {
        var nodes = new ArrayList<>(List.of(node));
        while (nodes.getLast().isAnon() && !nodes.getLast().equals(end)) {
            var parent = Optional.ofNullable(nodes.getLast().getProperty(RDF.reifies))
                    .map(term -> (Resource) node.getModel().asRDFNode(term.getObject().asNode().getTriple().getSubject()))
                    .or(() -> subjects(node.getModel(), null, nodes.getLast()).findFirst());
            if (parent.isEmpty() || nodes.contains(parent.get())) break;
            nodes.add(parent.get());
        }
        return nodes;
    }

    // The modeling glossary: the terms that the statements above use, by category,
    // each with an example from the model. The page also takes the explanation of a term from here.
    String modelingGlossary(List<Sentence> sentences) {
        var groups = new LinkedHashMap<String, List<List<Cell>>>();
        subjects(model, RDF.type, SKOS.Collection).sorted(Comparator.comparing(category -> string(category, SKOS.notation)))
                .forEach(category -> groups.put(esc(string(category, SKOS.prefLabel)) + " <span>" + esc(string(category, SKOS.definition)) + "</span>", list(category, RDF.value).stream().map(RDFNode::asResource)
                        .filter(term -> explained.containsKey(name(term))).map(term -> row(term, sentences)).toList()));
        return "<section id=\"modeling-glossary\" aria-label=\"Modeling glossary\">\n<p>What the application does because of each term in the knowledge model. The terms and their meanings are the same for every domain; the examples come from this one. A term with <code>app:</code> is defined in this project; a term with <code>sh:</code> comes from <a href=\"https://www.w3.org/TR/shacl/\">SHACL</a>, a standard of the W3C.</p>\n"
                + GlossaryTable.html(List.of("Term", "Meaning", "Example in the knowledge model", "What the example leads to"), groups) + "</section>\n";
    }

    private List<Cell> row(Resource term, List<Sentence> sentences) {
        var example = example(term, sentences);
        return List.of(new Cell("<code>" + name(term) + "</code>", ""),
                new Cell("<span data-id=\"" + name(term) + "\">" + esc(explained.get(name(term))) + "</span>" + rule(term), ""),
                new Cell(example.map(Example::statement).or(() -> anyStatement(term)).map(statement -> "<code>" + brief(statement, term) + "</code>").orElse(""), ""),
                new Cell(example.map(Example::text).orElse("<span class=\"sources\">No sentence of its own</span>"), "generated"));
    }

    // What the plain explanation leaves out: the comment of the vocabulary without a language, with one line for each step.
    private String rule(Resource term) {
        return model.listStatements(term, RDFS.comment, (RDFNode) null).toList().stream().filter(comment -> comment.getLanguage().isEmpty()).findFirst()
                .map(comment -> "<details class=\"rule\"><summary>Exact rule</summary><p>" + esc(comment.getString().replaceAll("\\s*\\n\\s*(?!\\s|\\d+\\. )", " ")).replace("\n", "</p><p>") + "</p></details>").orElse("");
    }

    // A statement with the term, and the text that it leads to: a part of a sentence for this statement,
    // or else the sentence with the fewest other statements.
    private Optional<Example> example(Resource term, List<Sentence> sentences) {
        return Stream.<Function<Statement, List<Statement>>>of(List::of, this::above, this::below)
                .flatMap(near -> sentences.stream().flatMap(sentence -> sentence.reads().stream().flatMap(read -> near.apply(read).stream())
                                .filter(statement -> uses(statement, term)).map(statement -> new Example(statement, sentence)))
                        .filter(Example::exact).sorted(Example.CLEAREST))
                .findFirst();
    }

    private Optional<Statement> anyStatement(Resource term) {
        return model.listStatements().toList().stream().filter(statement -> uses(statement, term) && !ofVocabulary(statement.getSubject()))
                .min(Comparator.comparing(statement -> brief(statement, term)));
    }

    private record Example(Statement statement, Sentence sentence) {

        static final Comparator<Example> CLEAREST = Comparator.comparing((Example example) -> !example.sentence.because().containsKey(example.statement))
                .thenComparing(example -> example.sentence.reads().size()).thenComparing(example -> example.text().length());

        String text() {
            return sentence.plain(statement);
        }

        // Not a sentence of more parts of which none is for the statement.
        boolean exact() {
            return sentence.because().isEmpty() || sentence.because().containsKey(statement);
        }
    }

    // The statements that lead to the blank node of a statement.
    private List<Statement> above(Statement statement) {
        return upTo(statement.getSubject(), null).stream().filter(Resource::isAnon)
                .flatMap(node -> model.listStatements(null, null, node).toList().stream()).toList();
    }

    // The statements in the blank nodes of a statement, without the prefixes of a query: they lead to no text.
    private List<Statement> below(Statement statement) {
        return statement.getObject().isAnon() ? statement.getResource().listProperties().toList().stream().filter(inner -> !inner.getPredicate().equals(SH_PREFIXES))
                .flatMap(inner -> Stream.concat(Stream.of(inner), below(inner).stream())).toList() : List.of();
    }

    private static boolean uses(Statement statement, Resource term) {
        return statement.getPredicate().equals(term) || statement.getObject().equals(term) && !statement.getPredicate().equals(RDF.first);
    }

    private static boolean ofVocabulary(Resource subject) {
        return ACTION.getNameSpace().equals(top(subject).getNameSpace());
    }

    // A statement in one line, with its term marked, and without what is in its blank nodes and long texts.
    private String brief(Statement statement, Resource term) {
        var object = statement.getObject();
        return (statement.getSubject().isAnon() ? "" : marked(statement.getSubject(), term) + " ")
                + (statement.getPredicate().equals(RDF.type) ? "a" : marked(statement.getPredicate(), term)) + " "
                + (object.isLiteral() ? object.asLiteral().getLexicalForm().contains("\n") ? "\"\"\" … \"\"\"" : literal(object.asLiteral())
                : object.isURIResource() ? marked(object.asResource(), term)
                : object.asResource().hasProperty(RDF.first) ? "( … )" : "[ … ]");
    }

    private String marked(Resource resource, Resource term) {
        return resource.equals(term) ? "<b>" + esc(name(resource)) + "</b>" : esc(name(resource));
    }

    // The statements of a subject that pass the filter; the blank nodes in them are written whole.
    private String block(Resource subject, Predicate<Statement> include) {
        var html = new StringBuilder("<pre class=\"ttl\">").append(name(subject));
        var statements = statements(subject).stream().filter(include).toList();
        lines(statements, 1, html);
        return html.append(" .</pre>").toString();
    }

    // The reifiers of a statement: the subjects of its RDF 1.2 annotations.
    static List<Resource> reifiers(Statement statement) {
        var model = statement.getModel();
        var term = NodeFactory.createTripleTerm(statement.asTriple());
        return model.getGraph().find(Node.ANY, RDF.Nodes.reifies, term).toList().stream()
                .map(triple -> (Resource) model.asRDFNode(triple.getSubject()))
                .toList();
    }

    private void lines(List<Statement> statements, int depth, StringBuilder html) {
        var indent = "  ".repeat(depth);
        for (int i = 0; i < statements.size(); i++) {
            var statement = statements.get(i);
            html.append("\n").append(indent).append("<span data-t=\"").append(key(statement)).append("\">")
                    .append(predicate(statement)).append(" ").append(object(statement.getObject(), depth))
                    .append(annotation(statement)).append("</span>").append(i < statements.size() - 1 ? " ;" : "");
        }
    }

    private String annotation(Statement statement) {
        var parts = new ArrayList<String>();
        for (var reifier : reifiers(statement))
            for (var s : statements(reifier))
                if (!s.getPredicate().equals(RDF.reifies)) parts.add(predicate(s) + " " + object(s.getObject(), 0));
        return parts.isEmpty() ? "" : " <span class=\"annotation\">{| " + String.join(" ; ", parts) + " |}</span>";
    }

    private String object(RDFNode node, int depth) {
        if (node.isLiteral()) return literal(node.asLiteral());
        var resource = node.asResource();
        if (resource.isURIResource()) return term(resource);
        if (resource.equals(RDF.nil) || resource.hasProperty(RDF.first)) {
            var items = resource.as(RDFList.class).asJavaList().stream().map(item -> object(item, depth + 1)).toList();
            return "( " + String.join(" ", items) + " )";
        }
        var html = new StringBuilder("[");
        lines(statements(resource), depth + 1, html);
        return html.append("\n").append("  ".repeat(depth)).append("]").toString();
    }

    private String literal(Literal literal) {
        var text = literal.getLexicalForm();
        var type = literal.getDatatypeURI();
        if (XSDDatatype.XSDinteger.getURI().equals(type) || XSDDatatype.XSDboolean.getURI().equals(type)
                || XSDDatatype.XSDdecimal.getURI().equals(type)) return text;
        var quoted = text.contains("\n") ? "\"\"\"" + text + "\"\"\"" : "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        var suffix = !literal.getLanguage().isEmpty() ? "@" + literal.getLanguage()
                : type == null || XSDDatatype.XSDstring.getURI().equals(type) ? "" : "^^" + model.shortForm(type);
        return esc(quoted + suffix);
    }

    private String predicate(Statement statement) {
        return statement.getPredicate().equals(RDF.type) ? "a" : term(statement.getPredicate());
    }

    private String term(Resource resource) {
        var name = name(resource);
        var explanation = Set.of(ACTION.getNameSpace(), SH_PATH.getNameSpace()).contains(resource.getNameSpace())
                ? Optional.ofNullable(model.getProperty(resource, RDFS.comment, "en")) : Optional.<Statement>empty();
        explanation.ifPresent(comment -> explained.put(name, comment.getString()));
        return explanation.isPresent() ? "<span class=\"modeling-term\" data-term=\"" + name + "\">" + name + "</span>" : esc(name);
    }

    private String name(Resource resource) {
        if (resource.isAnon()) return "[]";
        var shortForm = model.shortForm(resource.getURI());
        return shortForm.equals(resource.getURI()) ? "<" + shortForm + ">" : shortForm;
    }

    // rdf:type first, then rdfs:label and rdfs:comment, then the other predicates by name.
    private List<Statement> statements(Resource subject) {
        Comparator<Statement> byPredicate = Comparator.comparing((Statement s) -> rank(s)).thenComparing(s -> name(s.getPredicate()));
        return subject.listProperties().toList().stream()
                .sorted(byPredicate.thenComparing(s -> stable(s.getObject())))
                .toList();
    }

    // A text of a node that does not depend on the ids of its blank nodes.
    private static String stable(RDFNode node) {
        if (!node.isAnon()) return node.toString();
        return node.asResource().listProperties().toList().stream()
                .map(s -> s.getPredicate().getURI() + " " + stable(s.getObject()))
                .sorted().toList().toString();
    }

    private static int rank(Statement statement) {
        if (statement.getPredicate().equals(RDF.type)) return 0;
        if (statement.getPredicate().equals(RDFS.label)) return 1;
        if (statement.getPredicate().equals(RDFS.comment)) return 2;
        return 3;
    }
}

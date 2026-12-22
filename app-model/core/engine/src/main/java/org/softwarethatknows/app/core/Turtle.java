package org.softwarethatknows.app.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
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

// Statements of a model as Turtle, in HTML: each statement is one line in a <span data-t="key">, so
// that a page can highlight the statements a sentence was written from. Blank nodes are written in
// place ([ ... ]), lists as ( ... ), and the RDF 1.2 annotations of a statement after it ({| ... |}).
// It is not the file: the order of the lines is the order of the predicates, and comments are lost.
final class Turtle {

    private final Model model;
    private final Map<Statement, String> keys;

    Turtle(Model model, Map<Statement, String> keys) {
        this.model = model;
        this.keys = keys;
    }

    // The key of a statement on the page: the same statement has the same key everywhere.
    static String key(Map<Statement, String> keys, Statement statement) {
        return keys.computeIfAbsent(statement, s -> "t" + (keys.size() + 1));
    }

    // The statements of a subject that pass the filter; the blank nodes in them are written whole.
    String block(Resource subject, Predicate<Statement> include) {
        var html = new StringBuilder("<pre class=\"ttl\">").append(name(subject));
        var statements = statements(subject).stream().filter(include).toList();
        lines(statements, 1, html);
        return html.append(" .</pre>").toString();
    }

    // The reifiers of a statement: the subjects of its RDF 1.2 annotations.
    static List<Resource> reifiers(Model model, Statement statement) {
        var term = NodeFactory.createTripleTerm(statement.asTriple());
        return model.getGraph().find(Node.ANY, RDF.Nodes.reifies, term).toList().stream()
                .map(triple -> (Resource) model.asRDFNode(triple.getSubject()))
                .toList();
    }

    private void lines(List<Statement> statements, int depth, StringBuilder html) {
        var indent = "  ".repeat(depth);
        for (int i = 0; i < statements.size(); i++) {
            var statement = statements.get(i);
            html.append("\n").append(indent).append("<span data-t=\"").append(key(keys, statement)).append("\">")
                    .append(predicate(statement)).append(" ").append(object(statement.getObject(), depth))
                    .append(annotation(statement)).append("</span>").append(i < statements.size() - 1 ? " ;" : "");
        }
    }

    private String annotation(Statement statement) {
        var parts = new ArrayList<String>();
        for (var reifier : reifiers(model, statement))
            for (var s : statements(reifier))
                if (!s.getPredicate().equals(RDF.reifies)) parts.add(predicate(s) + " " + object(s.getObject(), 0));
        return parts.isEmpty() ? "" : " <span class=\"annotation\">{| " + String.join(" ; ", parts) + " |}</span>";
    }

    private String object(RDFNode node, int depth) {
        if (node.isLiteral()) return literal(node.asLiteral());
        var resource = node.asResource();
        if (resource.isURIResource()) return Prose.esc(name(resource));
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
        return Prose.esc(quoted + suffix);
    }

    private String predicate(Statement statement) {
        return statement.getPredicate().equals(RDF.type) ? "a" : Prose.esc(name(statement.getPredicate()));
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

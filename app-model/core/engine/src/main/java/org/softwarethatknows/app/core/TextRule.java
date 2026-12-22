package org.softwarethatknows.app.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.graph.Node;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.query.QueryParseException;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.sparql.expr.E_StrConcat;
import org.apache.jena.sparql.expr.Expr;
import org.apache.jena.sparql.syntax.ElementBind;
import org.apache.jena.sparql.syntax.ElementGroup;
import org.apache.jena.sparql.syntax.ElementPathBlock;

/** A rule that joins texts of $this to one text: BIND (CONCAT(?first, " ", ?last) AS ?name). */
public record TextRule(Property derived, List<Part> parts) {

    /** A property of $this, or a fixed text. */
    public record Part(Optional<Property> property, String text) {}

    /** The rule in a CONSTRUCT query; empty for a query of another form. */
    public static Optional<TextRule> of(Model model, String construct) {
        try {
            var query = QueryFactory.create(Rdf.prefixes(model) + construct);
            var head = query.getConstructTemplate().getTriples();
            if (head.size() != 1 || !(query.getQueryPattern() instanceof ElementGroup group) || group.size() != 2
                    || !(group.get(0) instanceof ElementPathBlock facts) || !(group.get(1) instanceof ElementBind bind)
                    || !(bind.getExpr() instanceof E_StrConcat concat) || !head.getFirst().getObject().equals(bind.getVar())) return Optional.empty();
            var properties = new HashMap<Node, Property>();
            for (var fact : facts.getPattern()) {
                if (!fact.isTriple() || !isThis(fact.getSubject()) || !fact.getPredicate().isURI()) return Optional.empty();
                properties.put(fact.getObject(), model.createProperty(fact.getPredicate().getURI()));
            }
            var parts = concat.getArgs().stream().map(argument -> part(argument, properties)).toList();
            return parts.stream().allMatch(Optional::isPresent) && isThis(head.getFirst().getSubject())
                    ? Optional.of(new TextRule(model.createProperty(head.getFirst().getPredicate().getURI()), parts.stream().map(Optional::orElseThrow).toList()))
                    : Optional.empty();
        } catch (QueryParseException e) {
            return Optional.empty();
        }
    }

    private static Optional<Part> part(Expr argument, Map<Node, Property> properties) {
        if (argument.isConstant()) return Optional.of(new Part(Optional.empty(), argument.getConstant().asUnquotedString()));
        return Optional.ofNullable(argument.isVariable() ? properties.get(argument.asVar()) : null).map(property -> new Part(Optional.of(property), ""));
    }

    private static boolean isThis(Node node) {
        return node.isVariable() && node.getName().equals("this");
    }
}

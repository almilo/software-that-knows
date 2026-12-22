package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.jena.graph.Node;
import org.apache.jena.query.QueryException;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.sparql.expr.E_NotExists;
import org.apache.jena.sparql.expr.Expr;
import org.apache.jena.sparql.expr.ExprAggregator;
import org.apache.jena.sparql.expr.aggregate.AggCountVar;
import org.apache.jena.sparql.modify.request.UpdateModify;
import org.apache.jena.sparql.path.P_Link;
import org.apache.jena.sparql.path.P_Seq;
import org.apache.jena.sparql.path.Path;
import org.apache.jena.sparql.syntax.Element;
import org.apache.jena.sparql.syntax.ElementBind;
import org.apache.jena.sparql.syntax.ElementFilter;
import org.apache.jena.sparql.syntax.ElementGroup;
import org.apache.jena.sparql.syntax.ElementPathBlock;
import org.apache.jena.sparql.syntax.ElementSubQuery;
import org.apache.jena.update.UpdateFactory;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Rdf;

// The parts of a SPARQL query of a model, for the text that the comparison writes from it, and the answer to
// one question: can an action break an invariant?
//
// It reads the forms that models use. For another form it says so (an empty result), and the page
// then shows the formal form: it never guesses a text.
final class Queries {

    // <subject> <path> <object>; the path is a sequence of properties.
    record Fact(Node subject, List<Resource> path, Node object) {
        Resource first() {
            return path.getFirst();
        }
    }

    // absent: the facts of each NOT EXISTS. counts: a number, and what is counted. values: BIND.
    record Pattern(List<Fact> facts, List<List<Fact>> absent, List<Expr> filters,
            Map<String, Count> counts, Map<String, Expr> values) {
        Pattern() {
            this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
        }

        boolean onlyFacts() {
            return absent.isEmpty() && filters.isEmpty() && counts.isEmpty() && values.isEmpty();
        }
    }

    record Count(String variable, List<Fact> facts) {}

    // A query: its pattern, and the conditions on its groups (HAVING).
    record Select(Pattern pattern, List<Expr> having) {}

    // What an action adds: for each subject (a new resource, or $this) its properties and values.
    // where: how the other variables are found.
    record Effect(Map<Node, List<Fact>> added, Pattern where) {}

    // A derived value of the form a - count: the property a, and what is counted.
    record Difference(Resource derived, Resource total, Count count) {}

    private final Model model;
    private final String prefixes;

    Queries(Model model) {
        this.model = model;
        this.prefixes = Rdf.prefixes(model);
    }

    static boolean isVariable(Node node, String name) {
        return node.isVariable() && node.getName().equals(name);
    }

    // --- reading ---

    Optional<Select> query(Resource node, Property property) {
        var statement = node == null ? null : node.getProperty(property);
        if (statement == null) return Optional.empty();
        try {
            var query = QueryFactory.create(prefixes + statement.getString());
            return pattern(query.getQueryPattern())
                    .map(pattern -> new Select(pattern, query.hasHaving() ? query.getHavingExprs() : List.of()));
        } catch (QueryException e) {
            return Optional.empty();
        }
    }

    // The facts of an ASK query that has nothing else.
    Optional<List<Fact>> ask(Resource node) {
        return query(node, SH_ASK).map(Select::pattern).filter(Pattern::onlyFacts).map(Pattern::facts);
    }

    Optional<Effect> effect(Resource action) {
        var statement = action.getProperty(EFFECT);
        if (statement == null) return Optional.empty();
        try {
            var operations = UpdateFactory.create(statement.getString()).getOperations();
            if (operations.size() != 1 || !(operations.getFirst() instanceof UpdateModify update)
                    || !update.getDeleteQuads().isEmpty()) return Optional.empty();
            var added = new LinkedHashMap<Node, List<Fact>>();
            for (var quad : update.getInsertQuads()) {
                if (!quad.getPredicate().isURI()) return Optional.empty();
                added.computeIfAbsent(quad.getSubject(), s -> new ArrayList<>())
                        .add(new Fact(quad.getSubject(), List.of(resource(quad.getPredicate())), quad.getObject()));
            }
            return pattern(update.getWherePattern()).map(where -> new Effect(added, where));
        } catch (QueryException e) {
            return Optional.empty();
        }
    }

    // The rule that gives a derived property, when it is a difference: CONSTRUCT { $this <derived> ?x }
    // WHERE { $this <total> ?t . { SELECT (COUNT(?c) AS ?n) ... } BIND (?t - ?n AS ?x) }.
    Optional<Difference> difference(Resource rule) {
        var statement = rule.getProperty(SH_CONSTRUCT);
        if (statement == null) return Optional.empty();
        try {
            var query = QueryFactory.create(prefixes + statement.getString());
            var template = query.getConstructTemplate().getTriples();
            var read = pattern(query.getQueryPattern()).orElse(null);
            if (read == null || template.size() != 1 || !isVariable(template.getFirst().getSubject(), "this")
                    || !template.getFirst().getObject().isVariable() || read.values().size() != 1 || read.counts().size() != 1
                    || !read.absent().isEmpty() || !read.filters().isEmpty() || read.facts().size() != 1) return Optional.empty();
            var value = read.values().get(template.getFirst().getObject().getName());
            var total = read.facts().getFirst();
            var count = read.counts().entrySet().iterator().next();
            if (value == null || !isVariable(total.subject(), "this") || total.path().size() != 1
                    || !Comparison.of(value).filter(c -> c.is("-", total.object().getName(), count.getKey())).isPresent())
                return Optional.empty();
            return Optional.of(new Difference(resource(template.getFirst().getPredicate()), total.first(), count.getValue()));
        } catch (QueryException e) {
            return Optional.empty();
        }
    }

    // A variable, an operator, and a variable, a number or a resource.
    record Comparison(String operator, String left, String right, Integer number, Node value) {
        static Optional<Comparison> of(Expr expression) {
            if (!expression.isFunction() || expression.getFunction().numArgs() != 2) return Optional.empty();
            var function = expression.getFunction();
            var left = function.getArg(1);
            var right = function.getArg(2);
            var operator = function.getOpName();
            if (operator == null || !left.isVariable()) return Optional.empty();
            if (right.isVariable()) return Optional.of(new Comparison(operator, left.getVarName(), right.getVarName(), null, null));
            if (right.isConstant() && right.getConstant().isInteger())
                return Optional.of(new Comparison(operator, left.getVarName(), null, right.getConstant().getInteger().intValueExact(), null));
            if (right.isConstant() && right.getConstant().asNode().isURI())
                return Optional.of(new Comparison(operator, left.getVarName(), null, null, right.getConstant().asNode()));
            return Optional.empty();
        }

        boolean is(String operator, String left, String right) {
            return this.operator.equals(operator) && left.equals(this.left) && right.equals(this.right);
        }
    }

    // HAVING (COUNT(?x) > n): the variable, and the limit n.
    static Optional<Map.Entry<String, Integer>> limit(List<Expr> having) {
        if (having.size() != 1 || !having.getFirst().isFunction()) return Optional.empty();
        var function = having.getFirst().getFunction();
        if (!">".equals(function.getOpName()) || !(function.getArg(1) instanceof ExprAggregator aggregator)
                || !function.getArg(2).isConstant() || !function.getArg(2).getConstant().isInteger()) return Optional.empty();
        return counted(aggregator).map(v -> Map.entry(v, function.getArg(2).getConstant().getInteger().intValueExact()));
    }

    private static Optional<String> counted(Expr expression) {
        return expression instanceof ExprAggregator aggregator && aggregator.getAggregator() instanceof AggCountVar count
                && count.getExprList().size() == 1 && count.getExprList().get(0).isVariable()
                ? Optional.of(count.getExprList().get(0).getVarName()) : Optional.empty();
    }

    private Optional<Pattern> pattern(Element element) {
        var result = new Pattern();
        return read(element, result) ? Optional.of(result) : Optional.empty();
    }

    private boolean read(Element element, Pattern into) {
        switch (element) {
            case null -> { }
            case ElementGroup group -> {
                for (var part : group.getElements()) if (!read(part, into)) return false;
            }
            case ElementPathBlock block -> {
                for (var triple : block.getPattern()) {
                    var path = triple.isTriple()
                            ? triple.getPredicate().isURI() ? Optional.of(List.of(resource(triple.getPredicate()))) : Optional.<List<Resource>>empty()
                            : steps(triple.getPath());
                    if (path.isEmpty()) return false;
                    into.facts().add(new Fact(triple.getSubject(), path.get(), triple.getObject()));
                }
            }
            case ElementFilter filter -> {
                if (filter.getExpr() instanceof E_NotExists absent) {
                    var inner = pattern(absent.getElement());
                    if (inner.isEmpty() || !inner.get().onlyFacts()) return false;
                    into.absent().add(inner.get().facts());
                } else into.filters().add(filter.getExpr());
            }
            case ElementBind bind -> into.values().put(bind.getVar().getVarName(), bind.getExpr());
            case ElementSubQuery sub -> {
                var project = sub.getQuery().getProject();
                var inner = pattern(sub.getQuery().getQueryPattern());
                if (project.size() != 1 || inner.isEmpty() || !inner.get().onlyFacts() || !sub.getQuery().getGroupBy().isEmpty()) return false;
                var name = project.getVars().getFirst();
                var variable = project.getExpr(name) == null ? Optional.<String>empty() : counted(project.getExpr(name));
                if (variable.isEmpty()) return false;
                into.counts().put(name.getVarName(), new Count(variable.get(), inner.get().facts()));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private Optional<List<Resource>> steps(Path path) {
        if (path instanceof P_Link link) return Optional.of(List.of(resource(link.getNode())));
        if (!(path instanceof P_Seq sequence)) return Optional.empty();
        var left = steps(sequence.getLeft());
        var right = steps(sequence.getRight());
        if (left.isEmpty() || right.isEmpty()) return Optional.empty();
        var all = new ArrayList<>(left.get());
        all.addAll(right.get());
        return Optional.of(all);
    }

    private Resource resource(Node node) {
        return model.getResource(node.getURI());
    }

    // --- can an action break an invariant? ---

    // An invariant is a query whose rows are the violations. An action can break it only if it can add
    // a row. The answer is true in every case that this does not decide.
    boolean canBreak(Resource action, Resource invariant) {
        var effect = effect(action).orElse(null);
        var query = query(invariant, SH_SELECT).orElse(null);
        if (effect == null || query == null) return true;
        var pattern = query.pattern();
        if (!pattern.absent().isEmpty() || !pattern.counts().isEmpty()) return true;
        var change = new Change(action, effect);
        if (change.adds(pattern.facts())) return true;
        for (var fact : pattern.facts())
            for (var derived : fact.path())
                if (changesTheWrongWay(derived, fact, pattern, change)) return true;
        return false;
    }

    // Can the action change a derived value so that a comparison becomes true?
    private boolean changesTheWrongWay(Resource derived, Fact fact, Pattern pattern, Change change) {
        var rules = values(model, SH_RULE).map(RDFNode::asResource)
                .filter(rule -> rule.hasProperty(SH_CONSTRUCT)
                        && rule.getProperty(SH_CONSTRUCT).getString().contains(derived.getLocalName()))
                .toList();
        for (var rule : rules) {
            var difference = difference(rule).orElse(null);
            if (difference == null) return true;
            if (!difference.derived().equals(derived)) continue; // the rule only reads it
            if (change.adds(List.of(new Fact(fact.subject(), List.of(difference.total()), fact.object())))) return true;
            var lower = change.adds(difference.count().facts());
            var higher = change.removes(difference.count().facts());
            var comparison = pattern.filters().size() == 1 ? Comparison.of(pattern.filters().getFirst()).orElse(null) : null;
            var decided = comparison != null && comparison.number() != null && fact.object().isVariable()
                    && fact.object().getName().equals(comparison.left());
            if (!decided) {
                if (lower || higher) return true;
            } else if (comparison.operator().startsWith("<") ? lower : comparison.operator().startsWith(">") ? higher : lower || higher)
                return true;
        }
        return false;
    }

    // What is true after an action and was not before, and the reverse. A new resource has only the
    // properties that the effect gives it, so its states are known; $this has others too.
    private final class Change {
        final List<Set<Resource>> created = new ArrayList<>();
        final Set<Resource> gained = new HashSet<>();
        final Set<Resource> lost = new HashSet<>();

        Change(Resource action, Effect effect) {
            var classes = new HashMap<String, Resource>();
            action.listProperties(CREATES).forEach(s -> classes.put(
                    s.getProperty(VARIABLE).getString(), s.getProperty(CLASS).getResource()));
            effect.added().forEach((subject, facts) -> {
                var properties = facts.stream().map(Fact::first).collect(Collectors.toCollection(LinkedHashSet::new));
                var type = subject.isVariable() ? classes.get(subject.getName()) : null;
                var states = model.listSubjectsWithProperty(STATE_OF).toList();
                if (type != null) {
                    states.stream().filter(s -> type.equals(s.getPropertyResourceValue(STATE_OF)))
                            .filter(s -> stateProperty(s, false).map(properties::contains).orElse(true)
                                    && stateProperty(s, true).map(p -> !properties.contains(p)).orElse(true))
                            .toList().forEach(properties::add);
                    created.add(properties);
                } else {
                    gained.addAll(properties);
                    states.forEach(s -> {
                        if (stateProperty(s, false).map(properties::contains).orElse(false)) gained.add(s);
                        if (stateProperty(s, true).map(properties::contains).orElse(false)) lost.add(s);
                        if (stateProperty(s, false).isEmpty() && stateProperty(s, true).isEmpty()) {
                            gained.add(s);
                            lost.add(s);
                        }
                    });
                }
            });
        }

        // Can the facts be true for more resources than before?
        boolean adds(List<Fact> facts) {
            return bySubject(facts).stream().anyMatch(keys ->
                    created.stream().anyMatch(properties -> properties.containsAll(keys))
                            || keys.stream().anyMatch(gained::contains));
        }

        boolean removes(List<Fact> facts) {
            return bySubject(facts).stream().anyMatch(keys -> keys.stream().anyMatch(lost::contains));
        }

        // For each subject, its properties; for app:state, the state.
        private List<Set<Resource>> bySubject(List<Fact> facts) {
            var result = new LinkedHashMap<Node, Set<Resource>>();
            for (var fact : facts) result.computeIfAbsent(fact.subject(), s -> new LinkedHashSet<>()).add(key(fact));
            return List.copyOf(result.values());
        }

        private Resource key(Fact fact) {
            return fact.first().equals(IN) && fact.object().isURI() ? resource(fact.object()) : fact.first();
        }
    }

    // The property whose value (absent: whose missing value) puts something in a state.
    Optional<Resource> stateProperty(Resource state, boolean absent) {
        var pattern = query(state.getPropertyResourceValue(CONDITION), SH_ASK).map(Select::pattern).orElse(null);
        if (pattern == null || !pattern.filters().isEmpty() || !pattern.counts().isEmpty() || !pattern.values().isEmpty()) return Optional.empty();
        var facts = absent ? pattern.absent().size() == 1 && pattern.facts().isEmpty() ? pattern.absent().getFirst() : List.<Fact>of()
                : pattern.absent().isEmpty() ? pattern.facts() : List.<Fact>of();
        if (facts.size() != 1 || !isVariable(facts.getFirst().subject(), "this") || facts.getFirst().path().size() != 1
                || !facts.getFirst().object().isVariable() || isVariable(facts.getFirst().object(), "account")) return Optional.empty();
        return Optional.of(facts.getFirst().first());
    }

    static boolean isType(Fact fact) {
        return fact.first().equals(RDF.type);
    }
}

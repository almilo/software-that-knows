package org.softwarethatknows.app.relational;

import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.Triple;
import org.apache.jena.query.Query;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.sparql.algebra.Algebra;
import org.apache.jena.sparql.algebra.Op;
import org.apache.jena.sparql.algebra.op.OpBGP;
import org.apache.jena.sparql.algebra.op.OpExtend;
import org.apache.jena.sparql.algebra.op.OpFilter;
import org.apache.jena.sparql.algebra.op.OpGroup;
import org.apache.jena.sparql.algebra.op.OpJoin;
import org.apache.jena.sparql.algebra.op.OpPath;
import org.apache.jena.sparql.algebra.op.OpProject;
import org.apache.jena.sparql.algebra.op.OpSequence;
import org.apache.jena.sparql.algebra.op.OpTable;
import org.apache.jena.sparql.core.TriplePath;
import org.apache.jena.sparql.core.Var;
import org.apache.jena.sparql.expr.E_Add;
import org.apache.jena.sparql.expr.E_Bound;
import org.apache.jena.sparql.expr.E_Divide;
import org.apache.jena.sparql.expr.E_Equals;
import org.apache.jena.sparql.expr.E_Exists;
import org.apache.jena.sparql.expr.E_Function;
import org.apache.jena.sparql.expr.E_GreaterThan;
import org.apache.jena.sparql.expr.E_GreaterThanOrEqual;
import org.apache.jena.sparql.expr.E_LessThan;
import org.apache.jena.sparql.expr.E_LessThanOrEqual;
import org.apache.jena.sparql.expr.E_LogicalAnd;
import org.apache.jena.sparql.expr.E_LogicalNot;
import org.apache.jena.sparql.expr.E_LogicalOr;
import org.apache.jena.sparql.expr.E_Multiply;
import org.apache.jena.sparql.expr.E_NotEquals;
import org.apache.jena.sparql.expr.E_NotExists;
import org.apache.jena.sparql.expr.E_NumFloor;
import org.apache.jena.sparql.expr.E_Regex;
import org.apache.jena.sparql.expr.E_StrSubstring;
import org.apache.jena.sparql.expr.E_Subtract;
import org.apache.jena.sparql.expr.Expr;
import org.apache.jena.sparql.expr.ExprAggregator;
import org.apache.jena.sparql.expr.ExprFunction2;
import org.apache.jena.sparql.expr.ExprVar;
import org.apache.jena.sparql.expr.NodeValue;
import org.apache.jena.sparql.expr.aggregate.AggCount;
import org.apache.jena.sparql.expr.aggregate.AggCountVar;
import org.apache.jena.sparql.modify.request.UpdateModify;
import org.apache.jena.sparql.path.P_Link;
import org.apache.jena.sparql.path.P_Seq;
import org.apache.jena.sparql.path.Path;
import org.apache.jena.update.UpdateFactory;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.XSD;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.relational.Relational.Column;
import org.softwarethatknows.app.relational.Relational.Table;

// SPARQL of the model -> SQL of PostgreSQL, through the algebra of Jena. The subset of app.ttl:
// basic graph patterns over the properties of entities, FILTER, BIND, (NOT) EXISTS, app:state, and
// COUNT in a subquery that does not project $this. $this is bound before the query runs (the
// pre-binding of SHACL), so it is the same row in a subquery too. Anything else is Unsupported: the
// generator stops rather than write SQL with another meaning.
public final class SqlTranslator {

    private final Relational relational;
    private final String prefixes;

    public SqlTranslator(Relational relational) {
        this.relational = relational;
        this.prefixes = Rdf.prefixes(relational.model());
    }

    // A row of a table in the SQL: its alias. An empty alias writes bare column names (a CHECK). A
    // row known only by its key (a parameter, such as :account) has the key's SQL and no alias.
    public record Row(String alias, Table table, String key) {
        public Row(String alias, Table table) {
            this(alias, table, null);
        }

        String column(String name) {
            if (name.equals("id") && key != null) return key;
            if (key != null) throw new Unsupported("A column of a parameter row");
            return alias.isEmpty() ? name : alias + "." + name;
        }
    }

    // The parameters of an action: $account (a row of the account entity), $now, and the inputs.
    // In the SQL each is a token ":name", which the Java generator binds.
    public static final String ACCOUNT = ":account";
    public static final String NOW = ":now";
    public static final String ROLE_PARAMETER = ":role";
    public static final String THIS = ":this";

    // A variable is a row of a table, or a value (an SQL expression).
    private sealed interface Term permits RowTerm, ValueTerm {}

    private record RowTerm(Row row) implements Term {}

    private record ValueTerm(String sql) implements Term {}

    // The numbers of the rows (<table>_<n>) and of the steps of paths in one SQL statement.
    private static final class Numbers {
        int row;
        int step;
    }

    // What a pattern adds: the rows it reads (FROM) and the conditions (WHERE). A scope sees the
    // variables of its parent: all of them in (NOT) EXISTS, only $this in a subquery.
    private static final class Scope {
        final Numbers numbers;
        final Scope parent;
        final boolean seesAll;
        final List<String> from = new ArrayList<>();
        final List<String> where = new ArrayList<>();
        final Map<Var, Term> variables = new HashMap<>();
        boolean subquery;

        private Scope(Numbers numbers, Scope parent, boolean seesAll) {
            this.numbers = numbers;
            this.parent = parent;
            this.seesAll = seesAll;
        }

        Scope(Numbers numbers) {
            this(numbers, null, false);
        }

        Scope(Scope parent, boolean seesAll) {
            this(parent.numbers, parent, seesAll);
        }

        // The meaning of a variable, or null when nothing has bound it yet.
        Term lookup(Node variable) {
            var term = variables.get(Var.alloc(variable));
            if (term != null) return term;
            return parent != null && (seesAll || variable.getName().equals("this")) ? parent.lookup(variable) : null;
        }

        Term bound(Node variable) {
            var term = lookup(variable);
            if (term == null) throw new Unsupported("An unbound variable: " + variable);
            return term;
        }

        void bind(Node variable, Term term) {
            variables.put(Var.alloc(variable), term);
        }

        Row newRow(Table table) {
            var row = new Row(table.name() + "_" + ++numbers.row, table);
            from.add(table.name() + " " + row.alias());
            return row;
        }

        // The rest of a SELECT after its columns.
        String fromWhere() {
            return " FROM " + String.join(", ", from) + (where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where));
        }
    }

    // --- entry points ---

    // The condition of an ASK (a state, an access rule) for the row of $this.
    public String condition(String ask, Row focus) {
        return condition(ask, focus, new Numbers());
    }

    private String condition(String ask, Row focus, Numbers numbers) {
        var scope = focusScope(focus, numbers);
        translate(Algebra.compile(parse(ask).getQueryPattern()), scope);
        return exists(scope, false);
    }

    // The value that a rule (CONSTRUCT { $this <property> ?value } WHERE ...) gives the row of $this.
    public String derived(String construct, Row focus) {
        return derived(construct, focus, new Numbers());
    }

    private String derived(String construct, Row focus, Numbers numbers) {
        var query = parse(construct);
        var template = query.getConstructTemplate().getTriples();
        if (template.size() != 1 || !template.getFirst().getObject().isVariable())
            throw new Unsupported("A rule must construct one value of $this: " + construct);
        var scope = focusScope(focus, numbers);
        translate(Algebra.compile(query.getQueryPattern()), scope);
        if (!scope.from.isEmpty()) throw new Unsupported("A rule may read other rows only in a subquery: " + construct);
        var value = scope.bound(template.getFirst().getObject());
        if (!(value instanceof ValueTerm(var sql))) throw new Unsupported("A rule must give a value: " + construct);
        return sql;
    }

    // The condition that a constraint (SELECT $this ... ) finds a violation in one row, when it
    // reads that row only: then a CHECK of the table can say it.
    public Optional<String> rowViolation(String select, Table table) {
        var op = Algebra.compile(parse(select));
        if (op instanceof OpProject project) op = project.getSubOp();
        var scope = focusScope(new Row("", table), new Numbers());
        try {
            translate(op, scope);
        } catch (Unsupported e) {
            return Optional.empty();
        }
        return scope.subquery || !scope.from.isEmpty() ? Optional.empty() : Optional.of(String.join(" AND ", scope.where));
    }

    // The scope of one row that exists already: that of $this.
    private Scope focusScope(Row focus, Numbers numbers) {
        var scope = new Scope(numbers);
        scope.bind(Var.alloc("this"), new RowTerm(focus));
        bindParameters(scope);
        return scope;
    }

    // The scope of an action on one target row: the row whose key is :this.
    private Scope actionScope(Table target) {
        var scope = new Scope(new Numbers());
        var focus = scope.newRow(target);
        scope.where.add(focus.column("id") + " = " + THIS);
        scope.bind(Var.alloc("this"), new RowTerm(focus));
        bindParameters(scope);
        return scope;
    }

    private void bindParameters(Scope scope) {
        var account = values(relational.model(), ACCOUNT_CLASS).findFirst().orElseThrow().asResource();
        scope.bind(Var.alloc("account"), new RowTerm(new Row("", relational.table(account), ACCOUNT)));
        scope.bind(Var.alloc("now"), new ValueTerm(NOW));
    }

    // --- actions ---

    // SELECT EXISTS of an ASK in the scope of an action.
    public String ask(String ask, Table target) {
        var scope = actionScope(target);
        translate(Algebra.compile(parse(ask).getQueryPattern()), scope);
        return "SELECT EXISTS (SELECT 1" + scope.fromWhere() + ")";
    }

    // The query of a confirmation: the values of its variables, in the scope of an action.
    public String select(String select, Table target, List<String> variables) {
        var scope = actionScope(target);
        var query = parse(select);
        translate(Algebra.compile(query.getQueryPattern()), scope);
        return "SELECT " + columns(variables, scope) + scope.fromWhere();
    }

    // The variables of a message as columns.
    private static String columns(List<String> variables, Scope scope) {
        return variables.stream().map(v -> value(scope.bound(Var.alloc(v))) + " AS " + alias(v)).collect(Collectors.joining(", "));
    }

    // The name of a variable as a column of the result: PostgreSQL makes a name without quotes lower case.
    private static String alias(String variable) {
        return variable.equals(variable.toLowerCase(Locale.ROOT)) ? variable : "\"" + variable + "\"";
    }

    // The condition that the current account may read the row of $this: one branch for each role.
    public String readable(List<Resource> roles, Row focus) {
        var rules = subjects(relational.model(), SH_TARGET_CLASS, focus.table().entity())
                .flatMap(shape -> resources(shape, READABLE_BY).stream()).toList();
        var branches = roles.stream().flatMap(role -> rules.stream().filter(rule -> rule.hasProperty(ROLE, role))
                .map(rule -> "(" + ROLE_PARAMETER + " = " + quoted(string(role, CODE)) + resource(rule, WHEN)
                        .map(when -> " AND " + condition(string(when, SH_ASK), focus)).orElse("") + ")")).sorted().toList();
        return branches.isEmpty() ? "FALSE" : "(" + String.join(" OR ", branches) + ")";
    }

    // The value at the end of a path from the row of $this: a subquery when the path leaves the row.
    public String pathValue(List<? extends Resource> steps, Row focus) {
        var path = steps.stream().map(p -> "<" + p.getURI() + ">").collect(Collectors.joining("/"));
        var scope = focusScope(focus, new Numbers());
        translate(Algebra.compile(parse("SELECT ?value WHERE { $this " + path + " ?value }").getQueryPattern()), scope);
        var value = value(scope.bound(Var.alloc("value")));
        return scope.from.isEmpty() ? value : "(SELECT " + value + scope.fromWhere() + ")";
    }

    // The violations of a constraint (SELECT $this ... ) in all rows: an SQL query of the values its
    // message names.
    public String violations(String select, Table table, List<String> variables) {
        var query = parse(select);
        var op = Algebra.compile(query);
        if (op instanceof OpProject project) op = project.getSubOp();
        var scope = new Scope(new Numbers());
        var focus = scope.newRow(table);
        scope.bind(Var.alloc("this"), new RowTerm(focus));
        var having = new ArrayList<Expr>();
        String groupBy = "";
        if (op instanceof OpFilter filter && filter.getSubOp() instanceof OpGroup) {
            having.addAll(filter.getExprs().getList());
            op = filter.getSubOp();
        }
        if (op instanceof OpGroup group) {
            if (group.getGroupVars().size() != 1 || !group.getGroupVars().getVars().getFirst().getVarName().equals("this"))
                throw new Unsupported("A constraint may group only by $this");
            translate(group.getSubOp(), scope);
            for (ExprAggregator aggregator : group.getAggregators()) {
                if (!(aggregator.getAggregator() instanceof AggCount || aggregator.getAggregator() instanceof AggCountVar))
                    throw new Unsupported("Only COUNT is in the subset");
                scope.bind(aggregator.getVar(), new ValueTerm("count(*)"));
            }
            groupBy = " GROUP BY " + focus.column("id");
        } else {
            translate(op, scope);
        }
        var sql = "SELECT " + (variables.isEmpty() ? "1" : columns(variables, scope)) + scope.fromWhere() + groupBy;
        if (!having.isEmpty())
            sql += " HAVING " + having.stream().map(e -> expr(e, scope)).collect(Collectors.joining(" AND "));
        return sql;
    }

    // An effect (SPARQL Update: INSERT { } WHERE { }, with DELETE { } for values it replaces) as SQL
    // statements: an INSERT for each created row, an UPDATE for each changed row.
    public List<String> effect(String update, Table target, Map<String, Table> created) {
        return UpdateFactory.create(prefixes + update).getOperations().stream().flatMap(operation -> {
            if (!(operation instanceof UpdateModify modify)) throw new Unsupported("Only INSERT/DELETE ... WHERE is in the subset");
            return effect(modify, target, created).stream();
        }).toList();
    }

    private List<String> effect(UpdateModify modify, Table target, Map<String, Table> created) {
        var scope = actionScope(target);
        translate(Algebra.compile(modify.getWherePattern()), scope);
        // The columns that change, with their values: of each row that the effect names, a new one or one of the scope.
        var changes = new LinkedHashMap<Node, Map<String, String>>();
        for (var quad : modify.getDeleteQuads())
            changes.computeIfAbsent(quad.getSubject(), k -> new LinkedHashMap<>())
                    .put(column(row(quad.getSubject(), scope).table(), quad.getPredicate()).name(), "NULL");
        for (var quad : modify.getInsertQuads()) {
            var subject = quad.getSubject();
            var changed = changes.computeIfAbsent(subject, k -> new LinkedHashMap<>());
            if (quad.getPredicate().equals(RDF.type.asNode())) continue;
            var table = isNew(subject, created) ? created.get(subject.getName()) : row(subject, scope).table();
            changed.put(column(table, quad.getPredicate()).name(), value(quad.getObject(), scope));
        }
        return changes.entrySet().stream().map(change -> {
            var subject = change.getKey();
            var values = change.getValue();
            if (!isNew(subject, created)) return update(row(subject, scope), values, scope);
            return "INSERT INTO " + created.get(subject.getName()).name() + " (" + String.join(", ", values.keySet()) + ") SELECT "
                    + String.join(", ", values.values()) + scope.fromWhere();
        }).toList();
    }

    private static boolean isNew(Node subject, Map<String, Table> created) {
        return subject.isVariable() && created.containsKey(subject.getName());
    }

    private static Column column(Table table, Node property) {
        return table.column(ResourceFactory.createProperty(property.getURI()))
                .orElseThrow(() -> new Unsupported(property + " is not a column of " + table.name()));
    }

    // The value of a variable or of a constant.
    private String value(Node node, Scope scope) {
        return node.isVariable() ? value(scope.bound(node)) : literal(NodeValue.makeNode(node));
    }

    // UPDATE of one row of the scope; the other rows of the scope are in FROM.
    private String update(Row row, Map<String, String> sets, Scope scope) {
        var others = scope.from.stream().filter(f -> !f.endsWith(" " + row.alias())).toList();
        return "UPDATE " + row.table().name() + " AS " + row.alias() + " SET "
                + sets.entrySet().stream().map(e -> e.getKey() + " = " + e.getValue()).collect(Collectors.joining(", "))
                + (others.isEmpty() ? "" : " FROM " + String.join(", ", others))
                + " WHERE " + String.join(" AND ", scope.where);
    }

    private Query parse(String sparql) {
        return QueryFactory.create(prefixes + sparql);
    }

    // --- patterns ---

    private void translate(Op op, Scope scope) {
        switch (op) {
            case OpTable table when table.isJoinIdentity() -> {}
            case OpBGP bgp -> triples(new ArrayList<>(bgp.getPattern().getList()), scope);
            case OpJoin join -> {
                translate(join.getLeft(), scope);
                translate(join.getRight(), scope);
            }
            case OpSequence sequence -> sequence.getElements().forEach(e -> translate(e, scope));
            case OpFilter filter -> {
                translate(filter.getSubOp(), scope);
                for (var expr : filter.getExprs()) scope.where.add(expr(expr, scope));
            }
            case OpExtend extend -> {
                translate(extend.getSubOp(), scope);
                extend.getVarExprList().forEachExpr((v, e) -> scope.bind(v, new ValueTerm(expr(e, scope))));
            }
            case OpProject project -> subquery(project, scope);
            case OpPath path -> triples(sequence(path.getTriplePath(), scope), scope);
            default -> throw new Unsupported("Pattern outside the subset: " + op.getName());
        }
    }

    // SELECT (COUNT(...) AS ?n) WHERE { ... } with no GROUP BY: a scalar subquery.
    private void subquery(OpProject project, Scope scope) {
        var op = project.getSubOp();
        if (!(op instanceof OpExtend extend) || !(extend.getSubOp() instanceof OpGroup group) || !group.getGroupVars().isEmpty())
            throw new Unsupported("Only a COUNT subquery without GROUP BY is in the subset");
        var inner = new Scope(scope, false);
        translate(group.getSubOp(), inner);
        var aggregates = new HashMap<Var, String>();
        for (ExprAggregator aggregator : group.getAggregators()) {
            var count = switch (aggregator.getAggregator()) {
                case AggCount c -> "count(*)";
                case AggCountVar c -> "count(*)";
                default -> throw new Unsupported("Only COUNT is in the subset");
            };
            aggregates.put(aggregator.getVar(), "(SELECT " + count + inner.fromWhere() + ")");
        }
        extend.getVarExprList().forEachExpr((v, e) -> {
            if (!(e instanceof ExprVar ev) || !aggregates.containsKey(ev.asVar())) throw new Unsupported("Only a counted value may be projected");
            scope.bind(v, new ValueTerm(aggregates.get(ev.asVar())));
        });
        scope.subquery = true;
    }

    // A sequence path (p1/p2/...) as triples, with a new variable between two steps.
    private static List<Triple> sequence(TriplePath path, Scope scope) {
        var links = new ArrayList<Node>();
        flatten(path.getPath(), links);
        var triples = new ArrayList<Triple>();
        var subject = path.getSubject();
        for (int i = 0; i < links.size(); i++) {
            var object = i == links.size() - 1 ? path.getObject() : Var.alloc("step_" + ++scope.numbers.step);
            triples.add(Triple.create(subject, links.get(i), object));
            subject = object;
        }
        return triples;
    }

    private static void flatten(Path path, List<Node> links) {
        switch (path) {
            case P_Link link -> links.add(link.getNode());
            case P_Seq seq -> {
                flatten(seq.getLeft(), links);
                flatten(seq.getRight(), links);
            }
            default -> throw new Unsupported("A path outside the subset: " + path);
        }
    }

    // Each triple reads a column of a row. A triple whose subject is not known yet waits until a
    // triple after it makes it known.
    private void triples(List<Triple> triples, Scope scope) {
        while (!triples.isEmpty()) {
            Triple next = null;
            for (var triple : triples) {
                var reverse = triple.getObject().isVariable() && known(triple.getObject(), scope)
                        && !triple.getPredicate().equals(RDF.type.asNode()) && !triple.getPredicate().equals(IN.asNode());
                if (known(triple.getSubject(), scope) || reverse) {
                    next = triple;
                    break;
                }
            }
            if (next == null) throw new Unsupported("A pattern that is not connected to $this: " + triples);
            triples.remove(next);
            triple(next, scope);
        }
    }

    private boolean known(Node node, Scope scope) {
        return !node.isVariable() || scope.lookup(node) != null;
    }

    private void triple(Triple triple, Scope scope) {
        var predicate = triple.getPredicate();
        if (!predicate.isURI()) throw new Unsupported("A predicate must be a property: " + triple);
        if (predicate.equals(IN.asNode())) {
            var row = row(triple.getSubject(), scope);
            var state = relational.model().getResource(triple.getObject().getURI());
            var condition = state.getPropertyResourceValue(CONDITION);
            if (condition == null) throw new Unsupported("Not a state: " + state);
            scope.where.add(condition(condition.getProperty(SH_ASK).getString(), row, scope.numbers));
            return;
        }
        var property = ResourceFactory.createProperty(predicate.getURI());
        var table = relational.tableOf(property);
        Row subject;
        if (known(triple.getSubject(), scope)) {
            subject = row(triple.getSubject(), scope);
            if (subject.key() != null) {
                var keyed = scope.newRow(subject.table());
                scope.where.add(keyed.column("id") + " = " + subject.key());
                subject = keyed;
            }
            if (!subject.table().equals(table)) throw new Unsupported(property + " is not a column of " + subject.table().name());
        } else {
            subject = scope.newRow(table);
            scope.bind(triple.getSubject(), new RowTerm(subject));
        }
        var derived = table.derived(property);
        if (derived.isPresent()) {
            value(triple.getObject(), "(" + derived(derived.get().construct(), subject, scope.numbers) + ")", false, scope);
            scope.subquery = true;
            return;
        }
        var column = table.column(property).orElseThrow();
        var sql = subject.column(column.name());
        if (column.reference()) {
            var target = relational.table(column.target().orElseThrow());
            var object = triple.getObject();
            if (known(object, scope)) {
                scope.where.add(sql + " = " + row(object, scope).column("id"));
            } else {
                var row = scope.newRow(target);
                scope.bind(object, new RowTerm(row));
                scope.where.add(row.column("id") + " = " + sql);
            }
            return;
        }
        value(triple.getObject(), sql, !column.required(), scope);
    }

    private void value(Node object, String sql, boolean nullable, Scope scope) {
        if (!known(object, scope)) {
            scope.bind(object, new ValueTerm(sql));
            if (nullable) scope.where.add(sql + " IS NOT NULL");
        } else {
            scope.where.add(sql + " = " + value(object, scope));
        }
    }

    private Row row(Node node, Scope scope) {
        if (!node.isVariable()) throw new Unsupported("A constant row: " + node);
        var term = scope.lookup(node);
        if (term instanceof RowTerm(var row)) return row;
        throw new Unsupported("Not a row: " + node);
    }

    // --- expressions ---

    private String expr(Expr expr, Scope scope) {
        return switch (expr) {
            case ExprVar v -> value(scope.bound(v.asVar()));
            case NodeValue n -> literal(n);
            case E_LogicalAnd e -> binary(e, "AND", scope);
            case E_LogicalOr e -> binary(e, "OR", scope);
            case E_LogicalNot e -> "NOT (" + expr(e.getArg(), scope) + ")";
            case E_Equals e -> binary(e, "=", scope);
            case E_NotEquals e -> binary(e, "<>", scope);
            case E_LessThan e -> binary(e, "<", scope);
            case E_LessThanOrEqual e -> binary(e, "<=", scope);
            case E_GreaterThan e -> binary(e, ">", scope);
            case E_GreaterThanOrEqual e -> binary(e, ">=", scope);
            case E_Add e -> binary(e, "+", scope);
            case E_Subtract e -> binary(e, "-", scope);
            case E_Multiply e -> binary(e, "*", scope);
            // SPARQL divides integers exactly: so does numeric, not INTEGER
            case E_Divide e -> "(CAST(" + expr(e.getArg1(), scope) + " AS NUMERIC) / " + expr(e.getArg2(), scope) + ")";
            case E_NumFloor e -> "floor(" + expr(e.getArg(), scope) + ")";
            case E_Regex e -> {
                if (e.getArgs().size() != 2) throw new Unsupported("REGEX with flags");
                yield "(" + expr(e.getArg(1), scope) + " ~ " + expr(e.getArg(2), scope) + ")";
            }
            case E_StrSubstring e -> "substr(" + e.getArgs().stream().map(a -> expr(a, scope)).collect(Collectors.joining(", ")) + ")";
            case E_Function f when f.getFunctionIRI().equals(XSD.integer.getURI()) ->
                    "CAST(" + expr(f.getArg(1), scope) + " AS INTEGER)";
            case E_Bound e -> {
                var term = scope.lookup(e.getArg().asVar());
                yield term == null ? "FALSE" : value(term) + " IS NOT NULL";
            }
            case E_NotExists e -> exists(pattern(e.getGraphPattern(), scope), true);
            case E_Exists e -> exists(pattern(e.getGraphPattern(), scope), false);
            default -> throw new Unsupported("An expression outside the subset: " + expr);
        };
    }

    private Scope pattern(Op op, Scope parent) {
        var inner = new Scope(parent, true);
        translate(op, inner);
        return inner;
    }

    // EXISTS of a pattern: its conditions alone when it reads no other row.
    private String exists(Scope scope, boolean negated) {
        if (scope.from.isEmpty()) {
            var condition = scope.where.isEmpty() ? "TRUE" : String.join(" AND ", scope.where);
            if (!negated) return condition;
            if (scope.where.size() == 1 && condition.endsWith(" IS NOT NULL"))
                return condition.substring(0, condition.length() - " IS NOT NULL".length()) + " IS NULL";
            return "NOT (" + condition + ")";
        }
        return (negated ? "NOT " : "") + "EXISTS (SELECT 1" + scope.fromWhere() + ")";
    }

    private String binary(ExprFunction2 e, String operator, Scope scope) {
        return "(" + expr(e.getArg1(), scope) + " " + operator + " " + expr(e.getArg2(), scope) + ")";
    }

    private static String value(Term term) {
        return switch (term) {
            case RowTerm(var row) -> row.column("id");
            case ValueTerm(var sql) -> sql;
        };
    }

    private String literal(NodeValue n) {
        if (n.isIRI()) {
            var resource = relational.model().getResource(n.asNode().getURI());
            if (resource.hasProperty(CODE)) return quoted(string(resource, CODE));
            throw new Unsupported("A constant resource: " + resource);
        }
        if (n.isInteger()) return n.getInteger().toString();
        if (n.isDecimal() || n.isDouble()) return n.asNode().getLiteralLexicalForm();
        if (n.isBoolean()) return n.getBoolean() ? "TRUE" : "FALSE";
        if (n.isString()) return quoted(n.getString());
        throw new Unsupported("A constant outside the subset: " + n);
    }

    public static String quoted(String text) {
        return "'" + text.replace("'", "''") + "'";
    }
}

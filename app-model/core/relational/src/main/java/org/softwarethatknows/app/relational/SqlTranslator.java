package org.softwarethatknows.app.relational;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import org.apache.jena.sparql.algebra.op.OpProject;
import org.apache.jena.sparql.algebra.op.OpSequence;
import org.apache.jena.sparql.algebra.op.OpTable;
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
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Vocabulary;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.Relational.Unsupported;

// SPARQL of the model -> SQL of PostgreSQL, through the algebra of Jena. The subset of app.ttl:
// basic graph patterns over the properties of entities, FILTER, BIND, (NOT) EXISTS, app:state, and
// COUNT in a subquery that does not project $this. $this is bound before the query runs (the
// pre-binding of SHACL), so it is the same row in a subquery too. Anything else is Unsupported: the
// generator stops rather than write SQL with another meaning.
public final class SqlTranslator {

    private final Relational relational;
    private final String prefixes;
    private int aliases;

    public SqlTranslator(Relational relational) {
        this.relational = relational;
        this.prefixes = relational.model().listStatements(null, Vocabulary.SH_DECLARE, (org.apache.jena.rdf.model.RDFNode) null).toList().stream()
                .map(s -> s.getResource())
                .map(d -> "PREFIX " + d.getProperty(Vocabulary.SH_PREFIX).getString() + ": <"
                        + d.getProperty(Vocabulary.SH_NAMESPACE).getString() + ">\n")
                .distinct().collect(Collectors.joining());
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
    public static final String ROLE = ":role";
    public static final String THIS = ":this";

    // A variable is a row of a table, or a value (an SQL expression).
    sealed interface Term permits RowTerm, ValueTerm {}

    record RowTerm(Row row) implements Term {}

    record ValueTerm(String sql) implements Term {}

    // What a pattern adds: the rows it reads (FROM) and the conditions (WHERE). A scope sees the
    // variables of its parent: all of them in (NOT) EXISTS, only $this in a subquery.
    final class Scope {
        final Scope parent;
        final boolean seesAll;
        final List<String> from = new ArrayList<>();
        final List<String> where = new ArrayList<>();
        final Map<Var, Term> variables = new HashMap<>();
        boolean subquery;

        Scope(Scope parent, boolean seesAll) {
            this.parent = parent;
            this.seesAll = seesAll;
        }

        Term lookup(Var variable) {
            var term = variables.get(variable);
            if (term != null) return term;
            if (parent != null && (seesAll || variable.getVarName().equals("this"))) return parent.lookup(variable);
            return null;
        }

        Row newRow(Table table) {
            var row = new Row(table.name() + "_" + (++aliases), table);
            from.add(table.name() + " " + row.alias());
            return row;
        }

        boolean usesSubquery() {
            return subquery || !from.isEmpty();
        }
    }

    // --- entry points ---

    // The condition of an ASK (a state, an access rule) for the row of $this.
    public String condition(String ask, Row focus) {
        var scope = focusScope(focus);
        translate(Algebra.compile(parse(ask).getQueryPattern()), scope);
        return exists(scope, false);
    }

    // The value that a rule (CONSTRUCT { $this <property> ?value } WHERE ...) gives the row of $this.
    public String derived(String construct, Row focus) {
        var query = parse(construct);
        var template = query.getConstructTemplate().getTriples();
        if (template.size() != 1 || !template.getFirst().getObject().isVariable())
            throw new Unsupported("A rule must construct one value of $this: " + construct);
        var scope = focusScope(focus);
        translate(Algebra.compile(query.getQueryPattern()), scope);
        if (!scope.from.isEmpty()) throw new Unsupported("A rule may read other rows only in a subquery: " + construct);
        var value = scope.lookup(Var.alloc(template.getFirst().getObject()));
        if (!(value instanceof ValueTerm(var sql))) throw new Unsupported("A rule must give a value: " + construct);
        return sql;
    }

    // The condition that a constraint (SELECT $this ... ) finds a violation in one row, when it
    // reads that row only: then a CHECK of the table can say it. Otherwise null.
    public String rowViolation(String select, Table table) {
        var op = Algebra.compile(parse(select));
        if (op instanceof OpProject project) op = project.getSubOp();
        var scope = focusScope(new Row("", table));
        try {
            translate(op, scope);
        } catch (Unsupported e) {
            return null;
        }
        return scope.usesSubquery() ? null : String.join(" AND ", scope.where);
    }

    Scope focusScope(Row focus) {
        var scope = new Scope(null, false);
        scope.variables.put(Var.alloc("this"), new RowTerm(focus));
        scope.variables.put(Var.alloc("account"), new RowTerm(new Row("", accountTable(), ACCOUNT)));
        scope.variables.put(Var.alloc("now"), new ValueTerm(NOW));
        return scope;
    }

    Table accountTable() {
        var account = relational.model().listStatements(null, Vocabulary.ACCOUNT_CLASS, (org.apache.jena.rdf.model.RDFNode) null)
                .toList().getFirst().getResource();
        return relational.table(account);
    }

    // The scope of an action on one target row: the row whose key is :this.
    public Scope actionScope(Table target) {
        var scope = new Scope(null, false);
        var focus = scope.newRow(target);
        scope.where.add(focus.column("id") + " = " + THIS);
        scope.variables.put(Var.alloc("this"), new RowTerm(focus));
        scope.variables.put(Var.alloc("account"), new RowTerm(new Row("", accountTable(), ACCOUNT)));
        scope.variables.put(Var.alloc("now"), new ValueTerm(NOW));
        return scope;
    }

    // --- actions ---

    // SELECT EXISTS of an ASK in the scope of an action.
    public String ask(String ask, Table target) {
        var scope = actionScope(target);
        translate(Algebra.compile(parse(ask).getQueryPattern()), scope);
        return "SELECT EXISTS (SELECT 1 FROM " + String.join(", ", scope.from) + where(scope) + ")";
    }

    // The query of a confirmation: the values of its variables, in the scope of an action.
    public String select(String select, Table target, List<String> variables) {
        var scope = actionScope(target);
        var query = parse(select);
        translate(Algebra.compile(query.getQueryPattern()), scope);
        var columns = variables.stream().map(v -> {
            var term = scope.lookup(Var.alloc(v));
            if (term == null) throw new Unsupported("The confirmation names ?" + v + ", which its query does not bind");
            return value(term) + " AS " + v;
        }).toList();
        return "SELECT " + String.join(", ", columns) + " FROM " + String.join(", ", scope.from) + where(scope);
    }

    // The condition that the current account may read the row of $this: one branch for each role.
    public String readable(Table table, List<Resource> roles, String alias) {
        var branches = new ArrayList<String>();
        var holders = new ArrayList<Resource>(List.of(table.entity()));
        holders.addAll(relational.model().listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, table.entity()).toList());
        for (var role : roles) {
            var code = "'" + role.getProperty(Relational.CODE).getString() + "'";
            var rules = holders.stream().flatMap(h -> h.listProperties(Vocabulary.READABLE_BY).toList().stream())
                    .map(s -> s.getResource()).filter(r -> role.equals(r.getPropertyResourceValue(Vocabulary.ROLE))).toList();
            for (var rule : rules) {
                var when = rule.getPropertyResourceValue(Vocabulary.WHEN);
                branches.add(when == null ? "(" + ROLE + " = " + code + ")"
                        : "(" + ROLE + " = " + code + " AND " + condition(when.getProperty(Vocabulary.SH_ASK).getString(), new Row(alias, table)) + ")");
            }
        }
        return branches.isEmpty() ? "FALSE" : "(" + String.join(" OR ", branches) + ")";
    }

    // The value at the end of a path from the row of $this: a subquery when the path leaves the row.
    public String pathValue(List<? extends Resource> steps, Row focus) {
        var path = steps.stream().map(p -> "<" + p.getURI() + ">").collect(Collectors.joining("/"));
        var scope = focusScope(focus);
        translate(Algebra.compile(parse("SELECT ?value WHERE { $this " + path + " ?value }").getQueryPattern()), scope);
        var value = value(scope.lookup(Var.alloc("value")));
        return scope.from.isEmpty() ? value : "(SELECT " + value + " FROM " + String.join(", ", scope.from) + where(scope) + ")";
    }

    // The violations of a constraint (SELECT $this ... ) in all rows: an SQL query of the values its
    // message names.
    public String violations(String select, Table table, List<String> variables) {
        var query = parse(select);
        var op = Algebra.compile(query);
        if (op instanceof OpProject project) op = project.getSubOp();
        var scope = new Scope(null, false);
        var focus = scope.newRow(table);
        scope.variables.put(Var.alloc("this"), new RowTerm(focus));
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
                scope.variables.put(aggregator.getVar(), new ValueTerm("count(*)"));
            }
            groupBy = " GROUP BY " + focus.column("id");
        } else {
            translate(op, scope);
        }
        var columns = new ArrayList<String>();
        columns.add(focus.column("id") + " AS focus");
        for (var v : variables) {
            var term = scope.lookup(Var.alloc(v));
            if (term == null) throw new Unsupported("The message names ?" + v + ", which the constraint does not bind");
            columns.add(value(term) + " AS " + v);
        }
        var sql = "SELECT " + String.join(", ", columns) + " FROM " + String.join(", ", scope.from) + where(scope) + groupBy;
        if (!having.isEmpty())
            sql += " HAVING " + having.stream().map(e -> expr(e, scope)).collect(Collectors.joining(" AND "));
        return sql;
    }

    // An effect (SPARQL Update: INSERT { } WHERE { }, with DELETE { } for values it replaces) as SQL
    // statements: an INSERT for each created row, an UPDATE for each changed row.
    public List<String> effect(String update, Table target, Map<String, Table> created) {
        var request = org.apache.jena.update.UpdateFactory.create(prefixes + update);
        var statements = new ArrayList<String>();
        for (var operation : request.getOperations()) {
            if (!(operation instanceof org.apache.jena.sparql.modify.request.UpdateModify modify))
                throw new Unsupported("Only INSERT/DELETE ... WHERE is in the subset");
            var scope = actionScope(target);
            translate(Algebra.compile(modify.getWherePattern()), scope);
            var newRows = new java.util.LinkedHashMap<Var, Table>();
            for (var entry : created.entrySet()) {
                var v = Var.alloc(entry.getKey());
                newRows.put(v, entry.getValue());
                scope.variables.put(v, new ValueTerm("NEW_ROW"));
            }
            var inserts = new java.util.LinkedHashMap<Node, Map<String, String>>();
            for (var quad : modify.getInsertQuads()) {
                if (quad.getPredicate().equals(RDF.type.asNode())) {
                    inserts.computeIfAbsent(quad.getSubject(), k -> new java.util.LinkedHashMap<>());
                    continue;
                }
                var subjectTable = quad.getSubject().isVariable() && newRows.containsKey(Var.alloc(quad.getSubject()))
                        ? newRows.get(Var.alloc(quad.getSubject()))
                        : row(quad.getSubject(), scope).table();
                var property = ResourceFactory.createProperty(quad.getPredicate().getURI());
                var column = subjectTable.column(property).orElseThrow(() -> new Unsupported("No column for " + property));
                var object = quad.getObject();
                String value;
                if (object.isVariable()) {
                    var term = scope.lookup(Var.alloc(object));
                    if (term == null) throw new Unsupported("An unbound variable in an effect: " + object);
                    value = value(term);
                } else value = literal(NodeValue.makeNode(object));
                inserts.computeIfAbsent(quad.getSubject(), k -> new java.util.LinkedHashMap<>()).put(column.name(), value);
            }
            var deleted = new java.util.LinkedHashMap<Node, List<String>>();
            for (var quad : modify.getDeleteQuads()) {
                var row = row(quad.getSubject(), scope);
                var column = row.table().column(ResourceFactory.createProperty(quad.getPredicate().getURI())).orElseThrow();
                deleted.computeIfAbsent(quad.getSubject(), k -> new ArrayList<>()).add(column.name());
            }
            var from = String.join(", ", scope.from);
            for (var entry : inserts.entrySet()) {
                var subject = entry.getKey();
                if (subject.isVariable() && newRows.containsKey(Var.alloc(subject))) {
                    var table = newRows.get(Var.alloc(subject));
                    statements.add("INSERT INTO " + table.name() + " (" + String.join(", ", entry.getValue().keySet()) + ") SELECT "
                            + String.join(", ", entry.getValue().values()) + " FROM " + from + where(scope));
                } else {
                    var row = row(subject, scope);
                    var sets = new java.util.LinkedHashMap<String, String>();
                    deleted.getOrDefault(subject, List.of()).forEach(c -> sets.put(c, "NULL"));
                    sets.putAll(entry.getValue());
                    statements.add(update(row, sets, scope));
                }
            }
            for (var entry : deleted.entrySet())
                if (!inserts.containsKey(entry.getKey())) {
                    var sets = new java.util.LinkedHashMap<String, String>();
                    entry.getValue().forEach(c -> sets.put(c, "NULL"));
                    statements.add(update(row(entry.getKey(), scope), sets, scope));
                }
        }
        return statements;
    }

    // UPDATE of one row of the scope; the other rows of the scope are in FROM.
    String update(Row row, Map<String, String> sets, Scope scope) {
        var others = scope.from.stream().filter(f -> !f.endsWith(" " + row.alias())).toList();
        return "UPDATE " + row.table().name() + " AS " + row.alias() + " SET "
                + sets.entrySet().stream().map(e -> e.getKey() + " = " + e.getValue()).collect(Collectors.joining(", "))
                + (others.isEmpty() ? "" : " FROM " + String.join(", ", others)) + where(scope);
    }

    Query parse(String sparql) {
        return QueryFactory.create(prefixes + sparql);
    }

    // --- patterns ---

    void translate(Op op, Scope scope) {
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
                extend.getVarExprList().forEachExpr((v, e) -> scope.variables.put(v, new ValueTerm(expr(e, scope))));
            }
            case OpProject project -> subquery(project, scope);
            case org.apache.jena.sparql.algebra.op.OpPath path -> triples(sequence(path.getTriplePath()), scope);
            default -> throw new Unsupported("Pattern outside the subset: " + op.getName());
        }
    }

    // SELECT (COUNT(...) AS ?n) WHERE { ... } with no GROUP BY: a scalar subquery.
    void subquery(OpProject project, Scope scope) {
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
            aggregates.put(aggregator.getVar(), "(SELECT " + count + " FROM " + String.join(", ", inner.from)
                    + where(inner) + ")");
        }
        extend.getVarExprList().forEachExpr((v, e) -> {
            if (!(e instanceof ExprVar ev) || !aggregates.containsKey(ev.asVar())) throw new Unsupported("Only a counted value may be projected");
            scope.variables.put(v, new ValueTerm(aggregates.get(ev.asVar())));
        });
        scope.subquery = true;
    }

    // A sequence path (p1/p2/...) as triples, with a new variable between two steps.
    List<Triple> sequence(org.apache.jena.sparql.core.TriplePath path) {
        var links = new ArrayList<Node>();
        flatten(path.getPath(), links);
        var triples = new ArrayList<Triple>();
        var subject = path.getSubject();
        for (int i = 0; i < links.size(); i++) {
            var object = i == links.size() - 1 ? path.getObject() : Var.alloc("step_" + (++aliases));
            triples.add(Triple.create(subject, links.get(i), object));
            subject = object;
        }
        return triples;
    }

    static void flatten(org.apache.jena.sparql.path.Path path, List<Node> links) {
        switch (path) {
            case org.apache.jena.sparql.path.P_Link link -> links.add(link.getNode());
            case org.apache.jena.sparql.path.P_Seq seq -> {
                flatten(seq.getLeft(), links);
                flatten(seq.getRight(), links);
            }
            default -> throw new Unsupported("A path outside the subset: " + path);
        }
    }

    // Each triple reads a column of a row. A triple whose subject is not known yet waits until a
    // triple after it makes it known.
    void triples(List<Triple> triples, Scope scope) {
        while (!triples.isEmpty()) {
            Triple next = null;
            for (var triple : triples) {
                var reverse = triple.getObject().isVariable() && known(triple.getObject(), scope)
                        && !triple.getPredicate().equals(RDF.type.asNode()) && !triple.getPredicate().equals(Vocabulary.IN.asNode());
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

    boolean known(Node node, Scope scope) {
        return !node.isVariable() || scope.lookup(Var.alloc(node)) != null;
    }

    void triple(Triple triple, Scope scope) {
        var predicate = triple.getPredicate();
        if (!predicate.isURI()) throw new Unsupported("A predicate must be a property: " + triple);
        if (predicate.equals(Vocabulary.IN.asNode())) {
            var row = row(triple.getSubject(), scope);
            var state = relational.model().getResource(triple.getObject().getURI());
            var condition = state.getPropertyResourceValue(Vocabulary.CONDITION);
            if (condition == null) throw new Unsupported("Not a state: " + state);
            scope.where.add(condition(condition.getProperty(Vocabulary.SH_ASK).getString(), row));
            return;
        }
        var property = ResourceFactory.createProperty(predicate.getURI());
        var owner = relational.owner(property).orElseThrow(() -> new Unsupported("No column for " + property));
        Row subject;
        if (known(triple.getSubject(), scope)) {
            subject = row(triple.getSubject(), scope);
            if (subject.key() != null) {
                var keyed = scope.newRow(subject.table());
                scope.where.add(keyed.column("id") + " = " + subject.key());
                subject = keyed;
            }
            if (!subject.table().equals(owner)) throw new Unsupported(property + " is not a column of " + subject.table().name());
        } else {
            subject = scope.newRow(owner);
            scope.variables.put(Var.alloc(triple.getSubject()), new RowTerm(subject));
        }
        var derived = owner.derived().stream().filter(d -> d.property().equals(property)).findFirst();
        if (derived.isPresent()) {
            value(triple.getObject(), "(" + derived(derived.get().construct(), subject) + ")", false, scope);
            scope.subquery = true;
            return;
        }
        var column = owner.column(property).orElseThrow();
        var sql = subject.column(column.name());
        if (column.reference()) {
            var target = relational.table(column.target().orElseThrow());
            var object = triple.getObject();
            if (known(object, scope)) {
                scope.where.add(sql + " = " + row(object, scope).column("id"));
            } else {
                var row = scope.newRow(target);
                scope.variables.put(Var.alloc(object), new RowTerm(row));
                scope.where.add(row.column("id") + " = " + sql);
            }
            return;
        }
        value(triple.getObject(), sql, !column.required(), scope);
    }

    void value(Node object, String sql, boolean nullable, Scope scope) {
        if (object.isVariable() && scope.lookup(Var.alloc(object)) == null) {
            scope.variables.put(Var.alloc(object), new ValueTerm(sql));
            if (nullable) scope.where.add(sql + " IS NOT NULL");
        } else {
            scope.where.add(sql + " = " + (object.isVariable() ? value(scope.lookup(Var.alloc(object))) : literal(NodeValue.makeNode(object))));
        }
    }

    Row row(Node node, Scope scope) {
        if (!node.isVariable()) throw new Unsupported("A constant row: " + node);
        var term = scope.lookup(Var.alloc(node));
        if (term instanceof RowTerm(var row)) return row;
        throw new Unsupported("Not a row: " + node);
    }

    // --- expressions ---

    String expr(Expr expr, Scope scope) {
        return switch (expr) {
            case ExprVar v -> {
                var term = scope.lookup(v.asVar());
                if (term == null) throw new Unsupported("An unbound variable: " + v);
                yield value(term);
            }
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
            case E_Function f when f.getFunctionIRI().equals(Relational.XSD + "integer") ->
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

    Scope pattern(Op op, Scope parent) {
        var inner = new Scope(parent, true);
        translate(op, inner);
        return inner;
    }

    // EXISTS of a pattern: its conditions alone when it reads no other row.
    String exists(Scope scope, boolean negated) {
        if (scope.from.isEmpty()) {
            var condition = scope.where.isEmpty() ? "TRUE" : String.join(" AND ", scope.where);
            if (!negated) return condition;
            if (scope.where.size() == 1 && condition.endsWith(" IS NOT NULL"))
                return condition.substring(0, condition.length() - " IS NOT NULL".length()) + " IS NULL";
            return "NOT (" + condition + ")";
        }
        return (negated ? "NOT " : "") + "EXISTS (SELECT 1 FROM " + String.join(", ", scope.from) + where(scope) + ")";
    }

    static String where(Scope scope) {
        return scope.where.isEmpty() ? "" : " WHERE " + String.join(" AND ", scope.where);
    }

    String binary(ExprFunction2 e, String operator, Scope scope) {
        return "(" + expr(e.getArg1(), scope) + " " + operator + " " + expr(e.getArg2(), scope) + ")";
    }

    static String value(Term term) {
        return switch (term) {
            case RowTerm(var row) -> row.column("id");
            case ValueTerm(var sql) -> sql;
        };
    }

    String literal(NodeValue n) {
        if (n.isIRI()) {
            var resource = relational.model().getResource(n.asNode().getURI());
            if (resource.hasProperty(Relational.CODE)) return "'" + resource.getProperty(Relational.CODE).getString() + "'";
            throw new Unsupported("A constant resource: " + resource);
        }
        if (n.isInteger()) return n.getInteger().toString();
        if (n.isDecimal() || n.isDouble()) return n.asNode().getLiteralLexicalForm();
        if (n.isBoolean()) return n.getBoolean() ? "TRUE" : "FALSE";
        if (n.isString()) return "'" + n.getString().replace("'", "''") + "'";
        throw new Unsupported("A constant outside the subset: " + n);
    }

    static Resource resource(String uri) {
        return ResourceFactory.createResource(uri);
    }
}

package org.softwarethatknows.app.springvaadin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.softwarethatknows.app.core.Vocabulary;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.Relational.Unsupported;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.SqlTranslator;
import org.softwarethatknows.app.relational.MigrationGenerator;

// The Java of the views of the tutorial's stack (Spring Boot, jOOQ, Vaadin Flow), package by
// feature: <base>.<feature>.domain holds the row type, the filter, the repository and the service;
// <base>.<feature>.ui the view. Names by convention:
//   view class      <local name of the app:View>View, route: the view's label in lower case
//   row type        <local name of the entity>ListItem; filter: <entity>Filter
//   repository      <view>Repository; service: <view>Service
//   components      the grid "<route>-grid", the search field "<route>-search", caption "Search"
public final class JavaGenerator {

    static final Property USE_CASE_VIEW = ResourceFactory.createProperty(Vocabulary.APP, "view");
    static final Property USE_CASE_ID = ResourceFactory.createProperty(Vocabulary.APP, "id");
    static final Property FEATURE = ResourceFactory.createProperty(Vocabulary.APP, "feature");
    static final Property CODE = ResourceFactory.createProperty(Vocabulary.APP, "code");
    static final Resource USE_CASE = ResourceFactory.createResource(Vocabulary.APP + "UseCase");
    static final Property USE_CASE_ACTION = ResourceFactory.createProperty(Vocabulary.APP, "action");
    static final Property CREATES = ResourceFactory.createProperty(Vocabulary.APP, "creates");
    static final Property VARIABLE = ResourceFactory.createProperty(Vocabulary.APP, "variable");
    static final Property CLASS = ResourceFactory.createProperty(Vocabulary.APP, "class");
    static final Property PRECONDITION = ResourceFactory.createProperty(Vocabulary.APP, "precondition");
    static final Property CONFIRMATION = ResourceFactory.createProperty(Vocabulary.APP, "confirmation");
    static final Property DATE_TIME_PATTERN = ResourceFactory.createProperty(Vocabulary.APP, "dateTimePattern");

    private final Relational relational;
    private final SqlTranslator translator;
    private final String base;
    private final java.util.Set<Resource> actions = new java.util.HashSet<>();

    public JavaGenerator(Relational relational) {
        this.relational = relational;
        this.translator = new SqlTranslator(relational);
        this.base = relational.basePackage();
    }

    // The files of the views of the use cases: path below src/main/java -> content.
    public Map<String, String> files(List<String> useCaseIds) {
        var files = new LinkedHashMap<String, String>();
        var useCases = relational.model().listSubjectsWithProperty(RDF.type, USE_CASE).toList().stream()
                .sorted(java.util.Comparator.comparing((Resource u) -> u.getProperty(USE_CASE_ID).getString())).toList();
        var chosen = useCases.stream().filter(u -> useCaseIds.contains(u.getProperty(USE_CASE_ID).getString())).toList();
        for (var useCase : chosen)
            for (var action : useCase.listProperties(USE_CASE_ACTION).toList()) actions.add(action.getResource());
        if (!actions.isEmpty()) core(files);
        for (var action : actions.stream().sorted(java.util.Comparator.comparing(Resource::getURI)).toList()) action(action, files);
        // A view of an action is in the use case of the view, or of the action
        var views = new LinkedHashMap<Resource, Integer>();
        for (var useCase : chosen) {
            for (var view : useCase.listProperties(USE_CASE_VIEW).toList())
                views.putIfAbsent(view.getResource(), useCases.indexOf(useCase) + 1);
            for (var action : useCase.listProperties(USE_CASE_ACTION).toList())
                for (var view : relational.model().listSubjectsWithProperty(Vocabulary.ROW_ACTION, action.getResource()).toList())
                    views.putIfAbsent(view, useCases.indexOf(useCases.stream().filter(u -> u.hasProperty(USE_CASE_VIEW, view)).findFirst().orElse(useCase)) + 1);
        }
        views.forEach((view, order) -> view(view, order, files));
        return files;
    }

    record Column(String field, String header, String javaType, boolean number, boolean nullable, String jooq) {}

    void view(Resource view, int menuOrder, Map<String, String> files) {
        var entity = view.getPropertyResourceValue(Vocabulary.SHOWS);
        var table = relational.table(entity);
        var feature = label(view.getPropertyResourceValue(FEATURE)).toLowerCase(Locale.ROOT);
        var domain = base + "." + feature + ".domain";
        var ui = base + "." + feature + ".ui";
        var name = relational.mapped(view, Relational.JAVA_NAME).orElse(view.getLocalName());
        var item = relational.mapped(view, Relational.ROW_TYPE).orElse(entity.getLocalName() + "ListItem");
        var filter = name + "Filter";
        var label = label(view);
        var route = label.toLowerCase(Locale.ROOT).replace(' ', '-');
        var tableName = table.derived().isEmpty() ? table.name() : MigrationGenerator.derivedName(table);
        var jooqTable = tableName.toUpperCase(Locale.ROOT);
        var focus = new SqlTranslator.Row(tableName, table);
        var columns = list(view, Vocabulary.COLUMN).stream().map(c -> column(c.asResource(), table, focus, jooqTable)).toList();
        var search = list(view, Vocabulary.SEARCH_ON).stream().map(p -> fieldOf(p, table, focus, jooqTable)).toList();
        var actors = view.listProperties(Vocabulary.ACTOR).toList().stream().map(s -> s.getResource()).toList();
        var codes = actors.stream().map(r -> "\"" + r.getProperty(CODE).getString() + "\"").sorted().collect(Collectors.joining(", "));
        var access = translator.readable(table, actors, tableName);
        var conditional = access.contains(SqlTranslator.ACCOUNT);
        var state = Optional.ofNullable(view.getPropertyResourceValue(Vocabulary.IN_STATE))
                .map(s -> translator.condition(s.getPropertyResourceValue(Vocabulary.CONDITION).getProperty(Vocabulary.SH_ASK).getString(), focus));
        var pattern = dateTimePattern();

        files.put(path(domain, "package-info"), packageInfo(domain));
        files.put(path(ui, "package-info"), packageInfo(ui));

        // The row type
        var components = new ArrayList<String>();
        components.add("long id");
        for (var c : columns) components.add((c.nullable() ? "@Nullable " : "") + c.javaType() + " " + c.field());
        files.put(path(domain, item), "package " + domain + ";\n\n"
                + (columns.stream().anyMatch(Column::nullable) ? "import org.jspecify.annotations.Nullable;\n\n" : "")
                + (columns.stream().anyMatch(c -> c.javaType().equals("LocalDateTime")) ? "import java.time.LocalDateTime;\n\n" : "")
                + generated() + "public record " + item + "(" + String.join(", ", components) + ") {\n}\n");

        // The filter
        files.put(path(domain, filter), "package " + domain + ";\n\nimport org.jspecify.annotations.Nullable;\n\n"
                + generated() + "public record " + filter + "(@Nullable String searchTerm) {\n}\n");

        // The repository: access to rows, state, search, order, derived values
        var select = new ArrayList<String>();
        select.add(jooqTable + ".ID");
        for (var c : columns) select.add(c.jooq());
        var order = list(view, Vocabulary.ORDER_BY).stream().map(RDFNode::asResource).map(o -> {
            var pathNode = o.getProperty(Vocabulary.SH_PATH).getObject();
            var field = fieldOf(pathNode, table, focus, jooqTable);
            if (datatypeOf(pathNode, table).endsWith("#string"))
                field += ".collate(\"" + (o.hasLiteral(Vocabulary.IGNORE_CASE, true)
                        ? MigrationGenerator.ORDERING_IGNORE_CASE : MigrationGenerator.ORDERING) + "\")";
            return field + (o.hasLiteral(Vocabulary.DESCENDING, true) ? ".desc()" : "");
        }).toList();
        var searchCondition = search.isEmpty() ? "DSL.noCondition()" : search.stream()
                .map(f -> f + ".containsIgnoreCase(searchTerm)")
                .collect(Collectors.joining("\n\t\t\t.or(", "", ")".repeat(search.size() - 1)));
        var accessCode = conditional
                ? """
                  	// Access to rows (app:readableBy): for the role of the account, the rows it may read.
                  	private Condition access() {
                  		var user = currentUser.require();
                  		String role = user.role().name();
                  		long account = user.appUserId();
                  		return DSL.condition(%s);
                  	}
                  """.formatted(bound(access))
                : """
                  	// Access to rows (app:readableBy): every role of the view reads every row.
                  	private Condition access() {
                  		return DSL.noCondition();
                  	}
                  """;
        files.put(path(domain, name + "Repository"), """
                package %1$s;

                %11$simport org.jooq.Condition;
                import org.jooq.DSLContext;
                import org.jooq.Records;
                import org.jooq.impl.DSL;
                import org.springframework.stereotype.Repository;

                import java.time.LocalDateTime;
                import java.util.List;

                import static %2$s.db.Tables.%3$s;

                %4$s@Repository
                public class %5$sRepository {

                	private final DSLContext ctx;
                %12$s
                	public %5$sRepository(DSLContext ctx%13$s) {
                		this.ctx = ctx;
                %14$s	}

                	public List<%6$s> findAll(%7$s filter, int offset, int limit) {
                		return ctx.select(%8$s)
                			.from(%3$s)
                			.where(conditions(filter))
                			.orderBy(%9$s)
                			.offset(offset)
                			.limit(limit)
                			.fetch(Records.mapping(%6$s::new));
                	}

                	public int count(%7$s filter) {
                		return ctx.fetchCount(%3$s, conditions(filter));
                	}

                	private Condition conditions(%7$s filter) {
                		return access().and(%15$s).and(search(filter));
                	}

                %16$s
                	// The search: spaces at the start and the end are ignored; an empty text keeps every row.
                	private static Condition search(%7$s filter) {
                		String searchTerm = filter.searchTerm() == null ? "" : filter.searchTerm().strip();
                		if (searchTerm.isEmpty()) {
                			return DSL.noCondition();
                		}
                		return %10$s;
                	}

                }
                """.formatted(domain, base, jooqTable, generated(), name, item, filter,
                String.join(", ", select), order.isEmpty() ? jooqTable + ".ID" : String.join(", ", order), searchCondition,
                conditional ? "import " + base + ".core.security.CurrentUser;\n" : "",
                conditional ? "\n\tprivate final CurrentUser currentUser;\n" : "",
                conditional ? ", CurrentUser currentUser" : "",
                conditional ? "\t\tthis.currentUser = currentUser;\n" : "",
                state.map(s -> "DSL.condition(\"" + java(s) + "\")").orElse("DSL.noCondition()"),
                accessCode));

        // The service
        files.put(path(domain, name + "Query"), """
                package %1$s;

                import org.springframework.stereotype.Service;
                import org.springframework.transaction.annotation.Transactional;

                import java.util.List;

                %2$s@Service
                @Transactional(readOnly = true)
                public class %3$sQuery {

                	private final %3$sRepository repository;

                	public %3$sQuery(%3$sRepository repository) {
                		this.repository = repository;
                	}

                	public List<%4$s> list(int offset, int limit, %5$s filter) {
                		return repository.findAll(filter, offset, limit);
                	}

                	public int count(%5$s filter) {
                		return repository.count(filter);
                	}

                }
                """.formatted(domain, generated(), name, item, filter));

        // The view
        var gridColumns = columns.stream().map(c -> {
            var value = c.javaType().equals("LocalDateTime") ? "row -> format(row." + c.field() + "())" : item + "::" + c.field();
            return "\t\tgrid.addColumn(" + value + ").setHeader(\"" + java(c.header()) + "\").setKey(\"" + c.field() + "\")"
                    + (c.number() ? ".setTextAlign(ColumnTextAlign.END)" : "") + ";";
        }).collect(Collectors.joining("\n"));
        var dates = columns.stream().anyMatch(c -> c.javaType().equals("LocalDateTime"));
        var emptyText = view.getProperty(Vocabulary.EMPTY_TEXT).getString();
        var noMatchText = Optional.ofNullable(view.getProperty(Vocabulary.NO_MATCH_TEXT)).map(s -> s.getString()).orElse(emptyText);
        var rowActions = view.listProperties(Vocabulary.ROW_ACTION).toList().stream().map(st -> st.getResource())
                .filter(actions::contains).sorted(java.util.Comparator.comparing(Resource::getURI)).toList();
        var imports = new StringBuilder();
        var fields = new StringBuilder();
        var parameters = new StringBuilder();
        var assignments = new StringBuilder();
        var toolbar = new StringBuilder();
        var methods = new StringBuilder();
        if (!search.isEmpty()) {
            imports.append("import com.vaadin.flow.component.textfield.TextField;\n")
                    .append("import com.vaadin.flow.data.value.ValueChangeMode;\n");
            fields.append("\tprivate final TextField search = new TextField(\"Search\");\n\n");
            toolbar.append("""
                    		search.setId("%1$s-search");
                    		search.setClearButtonVisible(true);
                    		search.setValueChangeMode(ValueChangeMode.LAZY);
                    		search.addValueChangeListener(_ -> refresh());
                    		toolbar.add(search);
                    """.formatted(feature));
        }
        for (var action : rowActions) {
            var actionName = action.getLocalName();
            var field = lowerFirst(actionName) + "Service";
            var actionPackage = base + "." + label(action.getPropertyResourceValue(FEATURE)).toLowerCase(Locale.ROOT) + ".domain";
            var actionCodes = action.listProperties(Vocabulary.ACTOR).toList().stream()
                    .map(st -> "\"" + st.getResource().getProperty(CODE).getString() + "\"").sorted().collect(Collectors.joining(", "));
            imports.append("import ").append(actionPackage).append(".").append(actionName).append("Service;\n");
            fields.append("\tprivate final transient ").append(actionName).append("Service ").append(field).append(";\n\n");
            parameters.append(", ").append(actionName).append("Service ").append(field);
            assignments.append("\t\tthis.").append(field).append(" = ").append(field).append(";\n");
            var button = lowerFirst(actionName) + "Button";
            toolbar.append("""
                    		var %1$s = new Button("%2$s", _ -> grid.asSingleSelect().getOptionalValue().ifPresent(this::%3$s));
                    		%1$s.setEnabled(false);
                    		grid.asSingleSelect().addValueChangeListener(event -> %1$s.setEnabled(event.getValue() != null));
                    		%1$s.setVisible(authenticationContext.hasAnyRole(%4$s));
                    		toolbar.add(%1$s);
                    """.formatted(button, java(label(action)), lowerFirst(actionName), actionCodes));
            methods.append("""

                    	// The action of the row: its confirmation, or the message of the invariant it would break.
                    	private void %1$s(%2$s row) {
                    		try {
                    			Notifier.success(%3$s.%1$s(row.id()));
                    			refresh();
                    		}
                    		catch (ActionRefusedException e) {
                    			Notifier.error(e.getMessage());
                    		}
                    	}
                    """.formatted(lowerFirst(actionName), item, field));
        }
        if (!rowActions.isEmpty()) {
            imports.append("import ").append(base).append(".core.model.ActionRefusedException;\n")
                    .append("import ").append(base).append(".core.ui.components.Notifier;\n")
                    .append("import com.vaadin.flow.component.button.Button;\n")
                    .append("import com.vaadin.flow.spring.security.AuthenticationContext;\n");
            parameters.append(", AuthenticationContext authenticationContext");
        }
        if (dates) {
            imports.append("import org.jspecify.annotations.Nullable;\n")
                    .append("import java.time.LocalDateTime;\n")
                    .append("import java.time.format.DateTimeFormatter;\n");
            fields.append("\t// app:dateTimePattern\n\tprivate static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern(\"")
                    .append(java(pattern.orElseThrow(() -> new Unsupported("A date column, but the model has no app:dateTimePattern"))))
                    .append("\");\n\n");
            methods.append("""

                    	private static String format(@Nullable LocalDateTime value) {
                    		return value == null ? "" : DATE_TIME.format(value);
                    	}
                    """);
        }
        var filterValue = search.isEmpty() ? "null" : "search.getValue()";
        var emptyState = search.isEmpty()
                ? "\t\tgrid.setEmptyStateText(EMPTY_TEXT);\n"
                : "\t\tboolean noRow = search.getValue().isBlank() || query.count(new " + filter + "(null)) == 0;\n"
                        + "\t\tgrid.setEmptyStateText(noRow ? EMPTY_TEXT : NO_MATCH_TEXT);\n";
        files.put(path(ui, name + "View"), """
                package %1$s;

                import %2$s.%3$s;
                import %2$s.%4$s;
                import %2$s.%5$sQuery;
                %14$simport com.vaadin.flow.component.grid.ColumnTextAlign;
                import com.vaadin.flow.component.grid.Grid;
                import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
                import com.vaadin.flow.component.orderedlayout.VerticalLayout;
                import com.vaadin.flow.router.Menu;
                import com.vaadin.flow.router.PageTitle;
                import com.vaadin.flow.router.Route;
                import jakarta.annotation.security.RolesAllowed;

                %6$s@RolesAllowed({ %7$s })
                @Route("%8$s")
                @PageTitle("%9$s")
                @Menu(title = "%9$s", order = %10$d)
                public class %5$sView extends VerticalLayout {

                	static final String EMPTY_TEXT = "%11$s";

                	static final String NO_MATCH_TEXT = "%12$s";

                	private final transient %5$sQuery query;

                	private final Grid<%4$s> grid = new Grid<>(%4$s.class, false);

                %15$s	public %5$sView(%5$sQuery query%16$s) {
                		this.query = query;
                %17$s		setSizeFull();

                		grid.setId("%20$s-grid");
                %13$s
                		grid.setItems(q -> this.query.list(q.getOffset(), q.getLimit(), filter()).stream(),
                				_ -> this.query.count(filter()));
                		grid.setSizeFull();

                		var toolbar = new HorizontalLayout();
                		toolbar.setAlignItems(Alignment.BASELINE);
                %18$s		add(toolbar, grid);
                		setFlexGrow(1, grid);
                		updateEmptyStateText();
                	}
                %19$s
                	private %3$s filter() {
                		return new %3$s(%21$s);
                	}

                	private void refresh() {
                		updateEmptyStateText();
                		grid.getDataProvider().refreshAll();
                	}

                	// app:emptyText when the account can see no row at all; app:noMatchText when it can see
                	// rows, but none agrees with the search text.
                	private void updateEmptyStateText() {
                %22$s	}

                }
                """.formatted(ui, domain, filter, item, name, generated(), codes, route, label, menuOrder,
                java(emptyText), java(noMatchText), gridColumns, imports, fields, parameters,
                assignments, toolbar, methods, feature, filterValue, emptyState));
    }

    Optional<String> dateTimePattern() {
        return relational.model().listStatements(null, DATE_TIME_PATTERN, (RDFNode) null).toList().stream()
                .map(s -> s.getString()).findFirst();
    }

    // --- actions ---

    // The classes that every action uses: its exceptions, and the check of the invariants.
    void core(Map<String, String> files) {
        var pkg = base + ".core.model";
        files.put(path(pkg, "package-info"), packageInfo(pkg));
        for (var exception : List.of(
                new String[] { "ActionRefusedException", "The action would break an invariant: its message says which. Nothing is changed." },
                new String[] { "NotFoundException", "The target does not exist for the account: not readable by it, or not in the state of the action." },
                new String[] { "PreconditionFailedException", "A precondition of the action is false: an error, not a flow." }))
            files.put(path(pkg, exception[0]), """
                    package %1$s;

                    %2$s// %3$s
                    public class %4$s extends RuntimeException {

                    	private final String text;

                    	public %4$s(String message) {
                    		super(message);
                    		this.text = message;
                    	}

                    	@Override
                    	public String getMessage() {
                    		return text;
                    	}

                    }
                    """.formatted(pkg, generated(), exception[1], exception[0]));
        var checks = new ArrayList<String>();
        var invariants = new ArrayList<String[]>();
        for (var table : relational.tables()) {
            for (var constraint : relational.constraints(table)) {
                var select = constraint.getProperty(MigrationGenerator.SH_SELECT).getString();
                if (translator.rowViolation(select, table) != null) continue;
                var message = constraint.getProperty(MigrationGenerator.SH_MESSAGE).getString();
                invariants.add(new String[] { message, translator.violations(select, table, placeholders(message)) });
            }
        }
        invariants.sort(java.util.Comparator.comparing(i -> i[0]));
        for (var invariant : invariants)
            checks.add("\t\tcheck(\"" + java(invariant[1]) + "\",\n\t\t\t\t\"" + java(invariant[0]) + "\");");
        files.put(path(pkg, "Transactions"), """
                package %1$s;

                import org.springframework.stereotype.Component;
                import org.springframework.transaction.PlatformTransactionManager;
                import org.springframework.transaction.TransactionDefinition;
                import org.springframework.transaction.support.TransactionTemplate;

                import java.sql.SQLException;
                import java.util.Objects;
                import java.util.concurrent.ThreadLocalRandom;
                import java.util.function.Supplier;

                %2$s// The transaction of an action. The invariants of the model must hold after every action,
                // also when actions run at the same time. The invariants that read other rows are checked by
                // queries in the transaction; with the isolation SERIALIZABLE, PostgreSQL guarantees that
                // the result is the same as if the actions ran one after the other, or it refuses one of
                // them with a serialization failure (SQLSTATE 40001). That action runs again from the start.
                @Component
                public class Transactions {

                	private static final int ATTEMPTS = 10;

                	private final TransactionTemplate template;

                	public Transactions(PlatformTransactionManager manager) {
                		this.template = new TransactionTemplate(manager);
                		this.template.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
                	}

                	public <T> T serializable(Supplier<T> action) {
                		for (int attempt = 1;; attempt++) {
                			try {
                				return Objects.requireNonNull(template.execute(_ -> action.get()));
                			}
                			catch (RuntimeException e) {
                				if (attempt == ATTEMPTS || !conflict(e)) {
                					throw e;
                				}
                				pause(attempt);
                			}
                		}
                	}

                	// A serialization failure or a deadlock, at any depth of the causes.
                	private static boolean conflict(Throwable e) {
                		for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                			if (cause instanceof SQLException sql
                					&& ("40001".equals(sql.getSQLState()) || "40P01".equals(sql.getSQLState()))) {
                				return true;
                			}
                		}
                		return false;
                	}

                	private static void pause(int attempt) {
                		try {
                			Thread.sleep(ThreadLocalRandom.current().nextLong(1, 5L * attempt + 1));
                		}
                		catch (InterruptedException e) {
                			Thread.currentThread().interrupt();
                			throw new IllegalStateException("Interrupted while an action waited to run again", e);
                		}
                	}

                }
                """.formatted(pkg, generated()));
        files.put(path(pkg, "Invariants"), """
                package %1$s;

                import org.jooq.DSLContext;
                import org.springframework.stereotype.Component;

                %2$s// The invariants that read more than one row (the others are CHECK constraints of the
                // tables). An action checks them after its effect, in its transaction: a violation refuses
                // the action, and the transaction changes nothing.
                @Component
                public class Invariants {

                	private final DSLContext ctx;

                	public Invariants(DSLContext ctx) {
                		this.ctx = ctx;
                	}

                	public void check() {
                %3$s
                	}

                	private void check(String violations, String message) {
                		var found = ctx.fetch(violations);
                		if (found.isNotEmpty()) {
                			var text = message;
                			for (var field : found.fields()) {
                				text = text.replace("{?" + field.getName() + "}", String.valueOf(found.get(0).get(field)));
                			}
                			throw new ActionRefusedException(text);
                		}
                	}

                }
                """.formatted(pkg, generated(), String.join("\n", checks)));
    }

    // One service for each action, in the order of the meaning of app:Action.
    void action(Resource action, Map<String, String> files) {
        var name = action.getLocalName();
        var pkg = base + "." + label(action.getPropertyResourceValue(FEATURE)).toLowerCase(Locale.ROOT) + ".domain";
        var targetEntity = action.getPropertyResourceValue(Vocabulary.TARGET);
        if (targetEntity == null) throw new Unsupported("An action without a target: not generated yet (" + action + ")");
        if (action.hasProperty(Vocabulary.INPUT)) throw new Unsupported("An action with inputs: not generated yet (" + action + ")");
        var target = relational.table(targetEntity);
        var actors = action.listProperties(Vocabulary.ACTOR).toList().stream().map(st -> st.getResource()).toList();
        var codes = actors.stream().map(r -> "\"" + r.getProperty(CODE).getString() + "\"").sorted().collect(Collectors.joining(", "));
        var body = new StringBuilder();

        // 2. The target: readable by the account and in the state of the action, or it does not exist.
        var found = "SELECT EXISTS (SELECT 1 FROM " + target.name() + " this_0 WHERE this_0.id = " + SqlTranslator.THIS
                + " AND " + translator.readable(target, actors, "this_0")
                + Optional.ofNullable(action.getPropertyResourceValue(Vocabulary.IN_STATE)).map(state -> " AND "
                        + translator.condition(state.getPropertyResourceValue(Vocabulary.CONDITION).getProperty(Vocabulary.SH_ASK).getString(),
                                new SqlTranslator.Row("this_0", target))).orElse("") + ")";
        body.append("\t\t// The target: readable by the account, in the state of the action; else it does not exist for it.\n")
                .append("\t\tif (!exists(").append(bound(found)).append(")) {\n")
                .append("\t\t\tthrow new NotFoundException(\"").append(java(label(targetEntity))).append(" \" + target + \" not found\");\n\t\t}\n");
        // 3. Preconditions
        for (var precondition : action.listProperties(PRECONDITION).toList()) {
            var ask = precondition.getResource().getProperty(Vocabulary.SH_ASK).getString();
            body.append("\t\t// Precondition: ").append(ask.replace("\n", " ")).append("\n")
                    .append("\t\tif (!exists(").append(bound(translator.ask(ask, target))).append(")) {\n")
                    .append("\t\t\tthrow new PreconditionFailedException(\"").append(java(label(action))).append(": a precondition is false\");\n\t\t}\n");
        }
        // 4. The effect
        var created = new LinkedHashMap<String, Table>();
        for (var creates : action.listProperties(CREATES).toList())
            created.put(creates.getResource().getProperty(VARIABLE).getString(),
                    relational.table(creates.getResource().getPropertyResourceValue(CLASS)));
        body.append("\t\t// The effect\n");
        for (var statement : translator.effect(action.getProperty(Vocabulary.EFFECT).getString(), target, created))
            body.append("\t\tctx.execute(").append(bound(statement)).append(");\n");
        // 5. The invariants
        body.append("\t\tinvariants.check();\n");
        // 6. The confirmation
        var confirmation = action.getPropertyResourceValue(CONFIRMATION);
        if (confirmation == null) {
            body.append("\t\treturn \"\";\n");
        } else {
            var text = label(confirmation);
            var names = placeholders(text);
            var select = confirmation.getProperty(Vocabulary.SH_SELECT);
            if (names.isEmpty() || select == null) {
                body.append("\t\treturn \"").append(java(text)).append("\";\n");
            } else {
                body.append("\t\tvar values = ctx.fetchSingle(").append(bound(translator.select(select.getString(), target, names))).append(");\n");
                var expression = "\"" + java(text) + "\"";
                for (var n : names) expression += ".replace(\"{?" + n + "}\", String.valueOf(values.get(\"" + n + "\")))";
                body.append("\t\treturn ").append(expression).append(";\n");
            }
        }
        files.put(path(pkg, name + "Service"), """
                package %1$s;

                import %2$s.core.model.Invariants;
                import %2$s.core.model.NotFoundException;
                import %2$s.core.model.PreconditionFailedException;
                import %2$s.core.model.Transactions;
                import %2$s.core.security.CurrentUser;
                import org.jooq.DSLContext;
                import org.springframework.security.access.AccessDeniedException;
                import org.springframework.stereotype.Service;

                import java.time.LocalDateTime;
                import java.util.List;

                %3$s// The action "%4$s" (app:Action): role; target; preconditions; effect; invariants, all or
                // nothing, in one serializable transaction (Transactions); confirmation.
                @Service
                public class %5$sService {

                	private final DSLContext ctx;

                	private final CurrentUser currentUser;

                	private final Invariants invariants;

                	private final Transactions transactions;

                	public %5$sService(DSLContext ctx, CurrentUser currentUser, Invariants invariants,
                			Transactions transactions) {
                		this.ctx = ctx;
                		this.currentUser = currentUser;
                		this.invariants = invariants;
                		this.transactions = transactions;
                	}

                	public String %6$s(long target) {
                		var user = currentUser.require();
                		String role = user.role().name();
                		if (!List.of(%7$s).contains(role)) {
                			throw new AccessDeniedException("The role " + role + " may not do %4$s");
                		}
                		long account = user.appUserId();
                		LocalDateTime now = LocalDateTime.now();
                		return transactions.serializable(() -> {
                %8$s		});
                	}

                	private boolean exists(String sql, Object... bindings) {
                		return Boolean.TRUE.equals(ctx.fetchValue(sql, bindings));
                	}

                }
                """.formatted(pkg, base, generated(), java(label(action)), name, lowerFirst(name), codes,
                        body.toString().replaceAll("(?m)^\t", "\t\t")));
    }

    // SQL with the tokens of the translator, as a Java string and its bind values, in order.
    static String bound(String sql) {
        var matcher = java.util.regex.Pattern.compile(":(this|account|role|now)\\b").matcher(sql);
        var values = new ArrayList<String>();
        var text = new StringBuilder();
        while (matcher.find()) {
            values.add(switch (matcher.group(1)) {
                case "this" -> "target";
                default -> matcher.group(1);
            });
            matcher.appendReplacement(text, "?");
        }
        matcher.appendTail(text);
        return "\"" + java(text.toString()) + "\"" + values.stream().map(v -> ", " + v).collect(Collectors.joining());
    }

    // The names of the {?name} placeholders of a message.
    static List<String> placeholders(String message) {
        var matcher = java.util.regex.Pattern.compile("\\{\\?(\\w+)\\}").matcher(message);
        var names = new ArrayList<String>();
        while (matcher.find()) if (!names.contains(matcher.group(1))) names.add(matcher.group(1));
        return names;
    }

    static String lowerFirst(String name) {
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    // Every role of the view must see the rows without a condition: a condition on the account is
    // not generated yet.
    void access(Resource entity, Resource role) {
        var holders = new ArrayList<Resource>(List.of(entity));
        holders.addAll(relational.model().listSubjectsWithProperty(Vocabulary.SH_TARGET_CLASS, entity).toList());
        var rules = holders.stream().flatMap(h -> h.listProperties(Vocabulary.READABLE_BY).toList().stream())
                .map(s -> s.getResource()).filter(r -> role.equals(r.getPropertyResourceValue(Vocabulary.ROLE))).toList();
        if (rules.isEmpty()) throw new Unsupported("The role " + role + " may not read " + entity);
        if (rules.stream().allMatch(r -> r.hasProperty(Vocabulary.WHEN)))
            throw new Unsupported("Access to rows with a condition on the account: not generated yet (" + role + ")");
    }

    Column column(Resource column, Table table, SqlTranslator.Row focus, String jooqTable) {
        var path = column.getProperty(Vocabulary.SH_PATH).getObject();
        var steps = steps(path);
        var last = steps.getLast();
        var header = Optional.ofNullable(column.getProperty(Vocabulary.SH_NAME)).map(s -> s.getString())
                .orElseGet(() -> name(last));
        var datatype = datatypeOf(path, table);
        var nullable = steps.size() == 1 ? table.column(last).map(c -> !c.required()).orElse(false) : !requiredAll(steps);
        var javaType = javaType(datatype, nullable);
        return new Column(last.getLocalName(), header, javaType, javaType.equals("int") || javaType.equals("Integer"), nullable,
                fieldOf(path, table, focus, jooqTable));
    }

    static String javaType(String datatype, boolean nullable) {
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> "String";
            case "integer", "int" -> nullable ? "Integer" : "int";
            case "dateTime" -> "LocalDateTime";
            default -> throw new Unsupported("A column type: " + datatype);
        };
    }

    // A value of the row in jOOQ: a field of the table, or, through other entities, a subquery.
    String fieldOf(RDFNode path, Table table, SqlTranslator.Row focus, String jooqTable) {
        var steps = steps(path);
        if (steps.size() == 1) return jooqTable + "." + field(table, steps.getFirst());
        var type = javaType(datatypeOf(path, table), true);
        return "DSL.field(\"" + java(translator.pathValue(steps, focus)) + "\", " + type + ".class)";
    }

    // Every step of the path has exactly one value.
    boolean requiredAll(List<Property> steps) {
        return steps.stream().allMatch(p -> relational.owner(p).flatMap(t -> t.column(p)).map(Relational.Column::required).orElse(false));
    }

    List<Property> steps(RDFNode path) {
        if (path.isURIResource()) return List.of(ResourceFactory.createProperty(path.asResource().getURI()));
        return path.as(RDFList.class).asJavaList().stream().map(n -> ResourceFactory.createProperty(n.asResource().getURI())).toList();
    }

    String datatypeOf(RDFNode path, Table table) {
        var last = steps(path).getLast();
        var owner = steps(path).size() == 1 ? table : relational.owner(last).orElseThrow(() -> new Unsupported("No column for " + last));
        return datatype(owner, last);
    }

    Property path(RDFNode path) {
        if (!path.isURIResource()) throw new Unsupported("A column through other entities: not generated yet");
        return ResourceFactory.createProperty(path.asResource().getURI());
    }

    String field(Table table, Property property) {
        var column = table.column(property).map(Relational.Column::name)
                .or(() -> table.derived().stream().filter(d -> d.property().equals(property)).map(Relational.Derived::name).findFirst())
                .orElseThrow(() -> new Unsupported("Not a column of " + table.name() + ": " + property));
        return column.toUpperCase(Locale.ROOT);
    }

    String datatype(Table table, Property property) {
        return table.column(property).flatMap(Relational.Column::datatype)
                .or(() -> table.derived().stream().filter(d -> d.property().equals(property)).map(Relational.Derived::datatype).findFirst())
                .orElseThrow(() -> new Unsupported("No datatype: " + property));
    }

    String name(Property property) {
        return relational.model().listSubjectsWithProperty(Vocabulary.SH_PATH, property).toList().stream()
                .map(s -> s.getProperty(Vocabulary.SH_NAME)).filter(java.util.Objects::nonNull)
                .map(s -> s.getString()).sorted().findFirst().orElse(property.getLocalName());
    }

    static String label(Resource resource) {
        return resource.listProperties(RDFS.label).toList().stream().map(s -> s.getLiteral())
                .filter(l -> l.getLanguage().isEmpty() || l.getLanguage().equals("en"))
                .map(l -> l.getString()).findFirst().orElse(resource.getLocalName());
    }

    static List<RDFNode> list(Resource subject, Property property) {
        var head = subject.getPropertyResourceValue(property);
        return head == null ? List.of() : head.as(RDFList.class).asJavaList();
    }

    static String path(String pkg, String type) {
        return pkg.replace('.', '/') + "/" + type + ".java";
    }

    static String packageInfo(String pkg) {
        return "@NullMarked\npackage " + pkg + ";\n\nimport org.jspecify.annotations.NullMarked;\n";
    }

    static String generated() {
        return "// Generated from the knowledge model by JavaGenerator. Do not change it here.\n";
    }

    static String java(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

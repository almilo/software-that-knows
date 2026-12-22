package org.softwarethatknows.app.springvaadin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.Engine;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.core.Vocabulary;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.Relational.Unsupported;
import org.softwarethatknows.app.relational.Relational;

// The test of the scenarios for the tutorial's stack: the reference engine runs each scenario, and
// its results are the expected results of the test, which does the same steps on the generated
// services and queries of the stack, on the same test data.
//   ScenarioTestGenerator <project> <mapping.ttl> <data.ttl> <scenarios.ttl> <use case id>... -- <model.ttl>...
//
// A scenario is in the test when the stack has every view and action of its steps. A step signs in
// the account by the property that map:signIn names, then calls the service of the action or the
// query of the view. The rows of a view are compared without their id; a date and time that the
// stack wrote during the test stands for the engine's time of the action ($now). An invalid or
// refused action is refused in the stack: the stack shows one of the messages of the engine.
// Between scenarios, the test puts the stored data back as it was.
public final class ScenarioTestGenerator {

    public static final String CLASS = "ModelScenariosTest";
    // The time of the actions for the engine: after every time in the test data.
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);
    static final String NOW_MARK = "{now}";
    static final Property SIGN_IN = ResourceFactory.createProperty(Relational.MAP, "signIn");
    static final Pattern NUMBER = Pattern.compile("(\\d+)$");

    private final Knowledge knowledge;
    private final Relational relational;
    private final Model data;
    private final String base;

    public ScenarioTestGenerator(Knowledge knowledge, Relational relational, Model data) {
        this.knowledge = knowledge;
        this.relational = relational;
        this.data = data;
        this.base = relational.basePackage();
    }

    public static void main(String[] args) throws IOException {
        var all = List.of(args);
        var split = all.indexOf("--");
        var project = Path.of(args[0]);
        var mapping = read(args[1]);
        var data = read(args[2]);
        var scenarios = read(args[3]);
        var models = all.subList(split + 1, all.size()).stream().map(Path::of).toArray(Path[]::new);
        var knowledge = Knowledge.load(models);
        var generator = new ScenarioTestGenerator(knowledge, new Relational(knowledge.model(), mapping), data);
        var file = generator.path();
        var path = project.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, generator.content(Scenarios.load(knowledge, scenarios), all.subList(4, split)));
        System.out.println("Generated " + path);
    }

    // The path of the test below the project.
    public String path() {
        return "src/test/java/" + JavaGenerator.path(base, CLASS);
    }

    public String content(List<Scenarios.Scenario> scenarios, List<String> useCaseIds) {
        var chosen = relational.model().listSubjectsWithProperty(RDF.type, JavaGenerator.USE_CASE).toList().stream()
                .filter(u -> useCaseIds.contains(u.getProperty(JavaGenerator.USE_CASE_ID).getString()))
                .toList();
        var actions = chosen.stream().flatMap(u -> u.listProperties(JavaGenerator.USE_CASE_ACTION).toList().stream())
                .map(s -> s.getResource()).collect(Collectors.toSet());
        var views = new LinkedHashSet<Resource>();
        chosen.forEach(u -> u.listProperties(JavaGenerator.USE_CASE_VIEW).forEach(s -> views.add(s.getResource())));
        actions.forEach(a -> views.addAll(relational.model().listSubjectsWithProperty(Vocabulary.ROW_ACTION, a).toList()));

        var included = scenarios.stream()
                .filter(s -> useCaseIds.contains(s.useCase()) && s.steps().stream().allMatch(step -> generated(step, actions, views)))
                .toList();
        var left = scenarios.stream().filter(s -> !included.contains(s)).map(Scenarios.Scenario::name).toList();
        var used = new TreeSet<String>();
        var methods = new StringBuilder();
        for (var scenario : included) methods.append(method(scenario, used));
        return header(used, left) + methods + helpers();
    }

    private boolean generated(Scenarios.Step step, Set<Resource> actions, Set<Resource> views) {
        return switch (step) {
            case Scenarios.Act act -> actions.contains(relational.model().wrapAsResource(act.action().asNode()));
            case Scenarios.Open open -> views.contains(relational.model().wrapAsResource(open.view().asNode()));
        };
    }

    private String method(Scenarios.Scenario scenario, Set<String> used) {
        var results = Scenarios.run(knowledge, data, scenario, NOW);
        var body = new StringBuilder();
        for (var resource : given(scenario.given())) body.append(insert(scenario.given(), resource));
        for (int i = 0; i < scenario.steps().size(); i++)
            body.append(step(scenario.steps().get(i), results.get(i), scenario.given(), used));
        var comments = scenario.basedOn().stream().map(test -> "\t// " + test + "\n").collect(Collectors.joining());
        return "\n" + comments
                + "\t@Test\n\t@DisplayName(\"" + JavaGenerator.java(scenario.name()) + "\")\n"
                + "\tvoid " + scenario.iri().getLocalName() + "() {\n" + body + "\t}\n";
    }

    private String step(Scenarios.Step step, Scenarios.Result result, Model given, Set<String> used) {
        var signIn = "\t\tsignIn(\"" + JavaGenerator.java(username(step.account(), given)) + "\");\n";
        return switch (step) {
            case Scenarios.Act act -> {
                var service = act.action().getLocalName() + "Service";
                used.add(domain(act.action()) + "." + service);
                var call = "() -> " + JavaGenerator.lowerFirst(service) + "." + JavaGenerator.lowerFirst(act.action().getLocalName())
                        + "(" + act.target().map(t -> id(t) + "L").orElse("") + ")";
                yield signIn + "\t\tassertOutcome(" + call + ", " + expected(result) + ");\n";
            }
            case Scenarios.Open open -> {
                var view = relational.model().wrapAsResource(open.view().asNode());
                var name = relational.mapped(view, Relational.JAVA_NAME).orElse(view.getLocalName());
                used.add(domain(view) + "." + name + "Query");
                used.add(domain(view) + "." + name + "Filter");
                var search = open.search().map(s -> "\"" + JavaGenerator.java(s) + "\"").orElse("null");
                var call = JavaGenerator.lowerFirst(name) + "Query.list(0, Integer.MAX_VALUE, new " + name + "Filter(" + search + "))";
                yield signIn + "\t\tassertRows(" + call + ", " + rows(result) + ");\n";
            }
        };
    }

    // The expected outcome: its kind, and the messages that the stack may show.
    private static String expected(Scenarios.Result result) {
        return switch (result) {
            case Scenarios.Outcome outcome when outcome.status() == Engine.Status.DONE ->
                    "\"DONE\", \"" + JavaGenerator.java(outcome.messages().isEmpty() ? "" : outcome.messages().getFirst()) + "\"";
            case Scenarios.Outcome outcome -> "\"REFUSED\"" + outcome.messages().stream()
                    .map(m -> ", \"" + JavaGenerator.java(m) + "\"").collect(Collectors.joining());
            case Scenarios.Failure failure -> "\"" + failure.kind().name() + "\"";
            case Scenarios.Rows rows -> throw new IllegalStateException("An action gave rows");
        };
    }

    private static String rows(Scenarios.Result result) {
        return switch (result) {
            case Scenarios.Rows rows -> rows.values().isEmpty() ? "List.of()" : rows.values().stream()
                    .map(values -> "\n\t\t\t\tList.of(" + values.stream()
                            .map(v -> "\"" + JavaGenerator.java(v.equals(lexical(NOW)) ? NOW_MARK : v) + "\"")
                            .collect(Collectors.joining(", ")) + ")")
                    .collect(Collectors.joining(",", "List.of(", ")"));
            case Scenarios.Failure failure -> throw new Unsupported("A view that is " + failure.kind() + ": not generated yet");
            case Scenarios.Outcome outcome -> throw new IllegalStateException("A view gave an outcome");
        };
    }

    // The given resources, in the order of the references of their tables, then by name.
    private List<Resource> given(Model given) {
        var order = tablesInOrder();
        return given.listSubjects().toList().stream()
                .sorted(Comparator.comparing((Resource r) -> order.indexOf(table(given, r))).thenComparing(Resource::getURI))
                .toList();
    }

    private String insert(Model given, Resource resource) {
        var table = table(given, resource);
        var columns = new ArrayList<String>(List.of("id"));
        var values = new ArrayList<String>(List.of(id(resource) + "L"));
        resource.listProperties().toList().stream()
                .filter(s -> !s.getPredicate().equals(RDF.type))
                .sorted(Comparator.comparing(s -> s.getPredicate().getURI()))
                .forEach(s -> {
                    var column = table.column(s.getPredicate())
                            .orElseThrow(() -> new Unsupported("Given data: " + s.getPredicate() + " is not a column of " + table.name()));
                    columns.add(column.name());
                    values.add(value(column, s.getObject()));
                });
        var marks = columns.stream().map(c -> "?").collect(Collectors.joining(", "));
        return "\t\tjdbc.sql(\"INSERT INTO " + table.name() + " (" + String.join(", ", columns) + ") VALUES (" + marks + ")\")\n"
                + "\t\t\t.params(" + String.join(", ", values) + ")\n\t\t\t.update();\n";
    }

    private Table table(Model given, Resource resource) {
        var type = given.getRequiredProperty(resource, RDF.type).getResource();
        return relational.table(relational.model().wrapAsResource(type.asNode()));
    }

    private String value(Relational.Column column, RDFNode node) {
        if (column.roles()) return "\"" + relational.model().wrapAsResource(node.asNode()).getRequiredProperty(JavaGenerator.CODE).getString() + "\"";
        if (column.reference()) return id(node.asResource()) + "L";
        var literal = node.asLiteral();
        return switch (literal.getDatatypeURI().substring(Relational.XSD.length())) {
            case "string" -> "\"" + JavaGenerator.java(literal.getString()) + "\"";
            case "integer", "int" -> literal.getLexicalForm();
            case "boolean" -> literal.getLexicalForm();
            case "dateTime" -> "LocalDateTime.parse(\"" + literal.getLexicalForm() + "\")";
            default -> throw new Unsupported("Given data: a value of type " + literal.getDatatypeURI());
        };
    }

    // The tables, each after the tables it refers to: the order to put data back, and its reverse to
    // remove it.
    List<Table> tablesInOrder() {
        var ordered = new ArrayList<Table>();
        var waiting = new ArrayList<>(relational.tables());
        while (!waiting.isEmpty()) {
            var next = waiting.stream()
                    .filter(t -> t.columns().stream().filter(Relational.Column::reference)
                            .map(c -> relational.table(c.target().orElseThrow()))
                            .allMatch(r -> r.equals(t) || ordered.contains(r)))
                    .findFirst()
                    .orElseThrow(() -> new Unsupported("Tables that refer to each other: " + waiting));
            ordered.add(next);
            waiting.remove(next);
        }
        return ordered;
    }

    // The account signs in by the value of the property that map:signIn names on its class.
    private String username(Resource account, Model given) {
        var accountClass = knowledge.accountClass();
        var property = relational.mappedResource(accountClass, SIGN_IN)
                .map(r -> ResourceFactory.createProperty(r.getURI()))
                .orElseThrow(() -> new Unsupported("The mapping names no map:signIn for " + accountClass));
        var all = ModelFactory.createDefaultModel().add(data).add(given);
        var value = all.getProperty(account, property);
        if (value == null) throw new Unsupported("The account " + account + " has no " + property);
        return value.getString();
    }

    // A resource of the test data has the id of its row at the end of its name: d:thing-902 is 902.
    static long id(Resource resource) {
        var matcher = NUMBER.matcher(resource.getLocalName());
        if (!matcher.find()) throw new Unsupported("No id at the end of the name of " + resource);
        return Long.parseLong(matcher.group(1));
    }

    private String domain(Resource feature) {
        var holder = relational.model().wrapAsResource(feature.asNode());
        return base + "." + JavaGenerator.label(holder.getPropertyResourceValue(JavaGenerator.FEATURE)).toLowerCase(Locale.ROOT) + ".domain";
    }

    private String header(Set<String> used, List<String> left) {
        var tables = tablesInOrder().stream().map(t -> "\"" + t.name() + "\"").collect(Collectors.joining(", "));
        var fields = used.stream()
                .map(type -> type.substring(type.lastIndexOf('.') + 1))
                .filter(type -> !type.endsWith("Filter"))
                .map(type -> "\n\t@Autowired\n\tprivate " + type + " " + JavaGenerator.lowerFirst(type) + ";\n")
                .collect(Collectors.joining());
        var imports = new TreeSet<String>(used);
        imports.addAll(List.of(
                base + ".core.model.ActionRefusedException",
                base + ".core.model.NotFoundException",
                base + ".core.model.PreconditionFailedException"));
        var notGenerated = left.isEmpty() ? "" : left.stream().map(name -> " *   " + name + "\n").collect(Collectors.joining(
                "", " * <p>\n * Not in this test, because the stack has not every view and action of their steps:\n", ""));
        return "package " + base + ";\n\n"
                + imports.stream().map(i -> "import " + i + ";\n").collect(Collectors.joining())
                + """
                import org.junit.jupiter.api.AfterAll;
                import org.junit.jupiter.api.AfterEach;
                import org.junit.jupiter.api.BeforeAll;
                import org.junit.jupiter.api.BeforeEach;
                import org.junit.jupiter.api.DisplayName;
                import org.junit.jupiter.api.Test;
                import org.junit.jupiter.api.TestInstance;
                import org.springframework.beans.factory.annotation.Autowired;
                import org.springframework.boot.test.context.SpringBootTest;
                import org.springframework.context.annotation.Import;
                import org.springframework.jdbc.core.simple.JdbcClient;
                import org.springframework.security.access.AccessDeniedException;
                import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
                import org.springframework.security.core.context.SecurityContextHolder;
                import org.springframework.security.core.userdetails.UserDetailsService;

                import java.time.LocalDateTime;
                import java.time.format.DateTimeFormatter;
                import java.util.Arrays;
                import java.util.List;
                import java.util.function.Supplier;

                import static org.assertj.core.api.Assertions.assertThat;

                /**
                 * Generated from the scenarios of the knowledge model by ScenarioTestGenerator. Do not change it
                 * here: change the scenarios or the model, and generate again.
                 * <p>
                 * The expected results are the results of the reference engine for the same steps on the same
                 * test data: the stack must decide as the model does. The rows of a view are compared without
                 * their id; "{now}" is a time that the stack wrote during the test. A refused action shows one
                 * of the messages of the engine.
                """
                + notGenerated
                + """
                 */
                @Import(TestcontainersConfiguration.class)
                @SpringBootTest
                @TestInstance(TestInstance.Lifecycle.PER_CLASS)
                class %s {

                	// Each table after the tables it refers to.
                	private static final List<String> TABLES = List.of(%s);

                	@Autowired
                	private JdbcClient jdbc;

                	@Autowired
                	private UserDetailsService users;
                %s
                	private LocalDateTime started;

                	// A copy of the stored data, to put it back after each scenario.
                	@BeforeAll
                	void copyTheTestData() {
                		TABLES.forEach(table -> {
                			jdbc.sql("DROP TABLE IF EXISTS scenario_copy_" + table).update();
                			jdbc.sql("CREATE TABLE scenario_copy_" + table + " AS SELECT * FROM " + table).update();
                		});
                	}

                	@BeforeEach
                	void start() {
                		started = LocalDateTime.now();
                	}

                	@AfterEach
                	void putTheTestDataBack() {
                		SecurityContextHolder.clearContext();
                		TABLES.reversed().forEach(table -> jdbc.sql("DELETE FROM " + table).update());
                		TABLES.forEach(table -> jdbc.sql("INSERT INTO " + table + " SELECT * FROM scenario_copy_" + table).update());
                	}

                	@AfterAll
                	void removeTheCopy() {
                		TABLES.forEach(table -> jdbc.sql("DROP TABLE scenario_copy_" + table).update());
                	}
                """.formatted(CLASS, tables, fields);
    }

    private static String helpers() {
        return """

                	private void signIn(String username) {
                		var user = users.loadUserByUsername(username);
                		SecurityContextHolder.getContext()
                			.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
                	}

                	// The kind of the outcome, and for DONE and REFUSED the message that the stack shows.
                	private void assertOutcome(Supplier<String> action, String kind, String... messages) {
                		var outcome = outcome(action);
                		assertThat(outcome[0]).as("the outcome").isEqualTo(kind);
                		if (messages.length > 0) {
                			assertThat(outcome[1]).as("the message").isIn(Arrays.asList(messages));
                		}
                	}

                	private static String[] outcome(Supplier<String> action) {
                		try {
                			return new String[] { "DONE", action.get() };
                		}
                		catch (ActionRefusedException refused) {
                			return new String[] { "REFUSED", refused.getMessage() };
                		}
                		catch (NotFoundException notFound) {
                			return new String[] { "NOT_FOUND", "" };
                		}
                		catch (PreconditionFailedException failed) {
                			return new String[] { "PRECONDITION_FAILED", "" };
                		}
                		catch (AccessDeniedException denied) {
                			return new String[] { "DENIED", "" };
                		}
                	}

                	private void assertRows(List<? extends Record> rows, List<List<String>> expected) {
                		assertThat(rows.stream().map(this::values).toList()).isEqualTo(expected);
                	}

                	// The values of a row without its id, as text, as the engine gives them.
                	private List<String> values(Record row) {
                		return Arrays.stream(row.getClass().getRecordComponents())
                			.filter(component -> !component.getName().equals("id"))
                			.map(component -> text(read(component, row)))
                			.toList();
                	}

                	private String text(Object value) {
                		if (value == null) {
                			return "";
                		}
                		if (value instanceof LocalDateTime time) {
                			return time.isBefore(started) || time.isAfter(LocalDateTime.now()) ? DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(time)
                					: "%s";
                		}
                		return String.valueOf(value);
                	}

                	private static Object read(java.lang.reflect.RecordComponent component, Record row) {
                		try {
                			return component.getAccessor().invoke(row);
                		}
                		catch (ReflectiveOperationException e) {
                			throw new IllegalStateException(e);
                		}
                	}

                }
                """.formatted(NOW_MARK);
    }

    private static String lexical(LocalDateTime time) {
        return time.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    private static Model read(String file) {
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, file);
        return model;
    }
}

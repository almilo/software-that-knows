package org.softwarethatknows.app.springvaadin;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.list;
import static org.softwarethatknows.app.core.Rdf.ofShape;
import static org.softwarethatknows.app.core.Rdf.resource;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Rdf.text;
import static org.softwarethatknows.app.core.Rdf.values;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.springvaadin.Templates.escape;
import static org.softwarethatknows.app.springvaadin.Templates.lowerFirst;
import static org.softwarethatknows.app.springvaadin.Templates.upperFirst;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.SourceVersion;
import org.apache.jena.graph.Node;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.sparql.modify.request.UpdateModify;
import org.apache.jena.sparql.syntax.ElementGroup;
import org.apache.jena.update.UpdateFactory;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.apache.jena.vocabulary.XSD;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.core.TextRule;
import org.softwarethatknows.app.relational.ApplicationReader;
import org.softwarethatknows.app.relational.MigrationGenerator;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.relational.Relational.Column;
import org.softwarethatknows.app.relational.Relational.Table;
import org.softwarethatknows.app.relational.Unsupported;

// The pages of an application without sign-in, as the templates write them: a search that starts with a
// button, the details of a row, and the form of an action; with the records and the repositories that they
// need. All SQL is the typed SQL of jOOQ. A part of the model that has no place here stops it (Unsupported).
//
// Java names: a record has the name of its entity, and its components the names of the columns (first_name:
// firstName). A row that an external entity gives (a choice) is a record inside the record; a link to another
// entity is its key (holderId for Holder).
final class PageReader {

    private static final Property ROUTE = Relational.term("route");
    private static final Property LAYOUT = Relational.term("layout");
    private static final Property KEY_TYPE = Relational.term("keyType");
    private static final Property JOOQ_PACKAGE = Relational.term("jooqPackage");
    private static final Property CARD_CLASS = Relational.term("cardClass");
    private static final Property LENGTH_NAME = Relational.term("lengthName");

    private static final Set<Property> SEARCH_TERMS = Set.of(FEATURE, ACTOR, SHOWS, COLUMN, SEARCH_ON, SEARCH_MATCH, SEARCH_LABEL,
            SEARCH_TEXT, OPENS, ONLY_MATCH_OPENS, ORDER_BY, EMPTY_TEXT, NO_MATCH_TEXT, VIEW_ACTION);
    private static final Set<Property> DETAILS_TERMS = Set.of(FEATURE, ACTOR, SHOWS, COLUMN, PART, VIEW_ACTION);
    private static final Set<Property> FORM_TERMS = Set.of(FEATURE, ACTOR, TARGET, UNDER, COLUMN, PART, INPUT, SUBMIT_TEXT, CREATES,
            EFFECT, REFUSED_TEXT, CONFIRMATION, NEXT, CANCEL);
    private static final Set<Property> CARD_TERMS = Set.of(THROUGH, COLUMN, ORDER_BY, EMPTY_TEXT, ROW_ACTION, PART);
    private static final Set<Property> LINE_TERMS = Set.of(THROUGH, COLUMN, ORDER_BY, EMPTY_TEXT);
    private static final Set<Property> COLUMN_TERMS = Set.of(SH_PATH, SH_NAME);
    private static final Set<Property> INPUT_TERMS = Set.of(SH_PATH, SH_NAME, SH_DESCRIPTION, SH_MESSAGE, SH_ORDER, SH_DATATYPE, SH_CLASS,
            SH_MIN_COUNT, SH_MAX_COUNT, SH_MAX_LENGTH, SH_PATTERN, SH_DEFAULT_VALUE, TRIMMED, NOT_AFTER, UNIQUE_WITHIN, IGNORE_CASE);

    // --- the records and the repositories ---

    // select: the value in jOOQ; column, stored: where an insert writes it, and the value of the record that it writes.
    record Component(String name, String type, String select, String column, String stored) {}

    record Derived(String name, String java) {}

    // from: the table, with the tables of the records inside this one.
    record Entity(String feature, String name, String table, String from, List<Component> components, List<Derived> derived, boolean dates,
            List<String> tables) {

        String variable() {
            return lowerFirst(name);
        }
    }

    record Linked(String method, String parameter, String column, String order) {}

    record Found(String method, String row, String values, String condition, String order) {}

    record Taken(String method, String name, String type, String parameter, String condition) {}

    record Choices(String method, Entity entity, String order) {}

    static final class Repository {

        final Entity entity;
        final String key;
        boolean found;
        boolean insert;
        boolean insertUnlessTaken;
        final Map<String, Linked> linked = new TreeMap<>();
        final List<Found> searches = new ArrayList<>();
        final List<Taken> taken = new ArrayList<>();
        final List<Choices> choices = new ArrayList<>();
        final Set<String> tables = new LinkedHashSet<>();

        Repository(Entity entity, String key) {
            this.entity = entity;
            this.key = key;
            tables.addAll(entity.tables());
        }

        String selected() {
            return PageReader.selected(entity);
        }

        List<Linked> links() {
            return List.copyOf(linked.values());
        }

    }

    // --- the pages; each text and each path is an expression of Java ---

    record Link(String label, String path) {}

    record Import(String feature, String type) {}

    record Bean(String type, String name) {}

    record Row(String feature, String name, Entity entity, List<String> joined) {}

    record Header(String name, String value) {}

    record Search(String feature, String name, String route, String label, String field, String button, Row row, Bean repository, String method,
            List<Header> columns, Optional<String> opens, boolean onlyMatchOpens, String message, List<Link> links,
            boolean dates) {}

    record Lines(Optional<String> label, String rows, String variable, String line, Optional<String> emptyText) {}

    record Card(String type, String variable, String title, List<String> fields, List<Link> links, List<Lines> parts, String arguments) {}

    record Cards(Optional<String> label, String rows, Card card, Optional<String> emptyText) {}

    record Details(String feature, String name, String route, String label, Loaded row, List<String> fields, List<Link> links, List<Cards> parts,
            List<Bean> repositories, List<Import> imports, boolean dates) {}

    // A row that the address names; only: a condition on it, for a row that is reached through another one.
    record Loaded(String type, String variable, String parameter, String repository, Optional<String> only, String notFoundText) {}

    record Rule(String condition, String message) {}

    record Field(String name, String caption, String type, String shape, String component, Optional<String> display, String required, boolean trimmed, boolean today,
            Optional<Length> length, List<Rule> rules, Optional<Unique> unique) {

        boolean isText() {
            return shape.equals("text");
        }

        boolean isDate() {
            return shape.equals("date");
        }

        boolean isChoice() {
            return shape.equals("choice");
        }

        String plural() {
            return name + "Choices";
        }
    }

    record Length(String constant, int value) {}

    record Unique(String parameter, String message, String method) {}

    // created: the arguments of the record that the form gives.
    record Form(String feature, String name, Entity entity, List<Import> imports, List<Field> fields, List<Length> lengths, List<Component> given, String created) {

        // Only a component that the form does not show needs a binding of its own.
        List<Component> unbound() {
            return entity.components().stream().filter(component -> fields.stream().noneMatch(field -> field.name().equals(component.name()))).toList();
        }

        List<String> parameters() {
            return fields.stream().flatMap(field -> Stream.concat(
                    field.isChoice() ? Stream.of("List<" + field.type() + "> " + field.plural()) : Stream.empty(),
                    field.unique().stream().map(unique -> "SerializablePredicate<" + field.type() + "> " + unique.parameter()))).toList();
        }
    }

    record FormPage(String feature, String name, String route, String label, String submitText, Form form, List<Loaded> loaded,
            List<String> fields, List<Lines> parts, Bean repository, List<Bean> repositories, List<Import> imports, List<String> arguments,
            String given, Optional<String> refusedText, Optional<String> confirmation, String next, String cancel, Optional<Unique> unique, boolean dates) {

        boolean entered() {
            return !loaded.isEmpty();
        }

        // The new row is named only when something reads it.
        boolean namesRow() {
            return unique.isPresent() || next.contains("+ id");
        }
    }

    private final Relational relational;
    private final Model model;
    private final ModelReader names;
    private final Map<Resource, Repository> repositories = new LinkedHashMap<>();
    private final Map<String, Row> rows = new TreeMap<>();
    private final Map<String, Entity> records = new TreeMap<>();

    PageReader(Relational relational, ModelReader names) {
        if (relational.model().contains(null, ACCOUNT_CLASS)) throw new Unsupported("Pages with sign-in: not generated yet");
        this.relational = relational;
        this.model = relational.model();
        this.names = names;
    }

    // --- what the pages need; complete when all pages are read ---

    List<Repository> repositories() {
        return List.copyOf(repositories.values());
    }

    List<Row> rows() {
        return List.copyOf(rows.values());
    }

    List<Entity> records() {
        return List.copyOf(records.values());
    }

    String basePackage() {
        return names.basePackage();
    }

    // The names that every template can read.
    Map<String, Object> common() {
        var layout = setting(LAYOUT);
        return Map.of("base", names.basePackage(), "key", key(), "jooq", setting(JOOQ_PACKAGE).orElse(names.basePackage() + ".db"),
                "layout", layout.map(name -> Map.of("type", name, "simple", name.substring(name.lastIndexOf('.') + 1))), "datePattern", datePattern(),
                "cardClass", setting(CARD_CLASS).orElse("card"));
    }

    // --- the search ---

    Search search(Resource view) {
        Relational.onlyKnown(view, SEARCH_TERMS);
        var shown = required(view, SHOWS).asResource();
        var entity = entity(shown);
        var repository = repository(shown);
        var paths = list(view, COLUMN).stream().map(RDFNode::asResource).toList();
        var joined = paths.stream().filter(column -> column.hasProperty(JOINED_BY)).map(column -> joined(column, shown, repository)).toList();
        var row = new Row(names.feature(view), names.mapped(view, ModelReader.ROW_TYPE).orElse(entity.name() + "ListItem"), entity,
                joined.stream().map(Header::name).toList());
        if (!row.feature().equals(entity.feature())) throw new Unsupported("A view in another feature than its rows: " + view);
        rows.put(row.name(), row);
        var headers = paths.stream().map(column -> {
            var name = columnName(column);
            if (column.hasProperty(JOINED_BY)) return new Header(name, "row." + joinedName(column) + "()");
            Relational.onlyKnown(column, COLUMN_TERMS);
            return new Header(name, textOf(shown, "row." + entity.variable() + "()", column));
        }).toList();
        var method = lowerFirst(view.getLocalName());
        var opens = resource(view, OPENS);
        repository.searches.add(new Found(method, row.name(),
                Stream.concat(Stream.of(entity.variable() + "()"), joined.stream().map(Header::value)).collect(Collectors.joining(",\n\t\t\t\t")),
                condition(view, shown), order(view, shown)));
        return new Search(names.feature(view), names.name(view), route(view), label(view), text(view, SEARCH_LABEL).orElse("Search"),
                text(view, SEARCH_TEXT).orElseThrow(() -> new Unsupported("A view without sign-in and without app:searchText: not generated yet (" + view + ")")), row, bean(shown), method, headers,
                opens.map(details -> path(details, Map.of(idName(shown), "row." + entity.variable() + "().id()"))),
                view.hasLiteral(ONLY_MATCH_OPENS, true), noRow(view),
                links(view, VIEW_ACTION, Map.of()), headers.stream().anyMatch(header -> header.value().startsWith("DATE.")));
    }

    // The text for no row: another one when the person searched for something.
    private static String noRow(Resource view) {
        var empty = "\"" + escape(string(view, EMPTY_TEXT)) + "\"";
        var noMatch = text(view, NO_MATCH_TEXT).map(text -> "\"" + escape(text) + "\"").orElse(empty);
        return noMatch.equals(empty) ? empty : "text.isEmpty() ? " + empty + " : " + noMatch;
    }

    // The values of the rows that link to this row, as one text.
    private Header joined(Resource column, Resource shown, Repository repository) {
        Relational.onlyKnown(column, Set.of(SH_PATH, SH_NAME, JOINED_BY));
        var path = list(column, SH_PATH);
        var link = path.isEmpty() ? Optional.<Property>empty() : Rdf.inverse(path.getFirst());
        if (path.size() != 2 || link.isEmpty() || !ofShape(model, link.get(), SH_CLASS).map(shown::equals).orElse(false))
            throw new Unsupported("app:joinedBy on a path that is not a link to the row and one of its properties: " + columnName(column));
        var other = relational.tableOf(link.get());
        var value = constant(other) + "." + constant(other.column(path.getLast().as(Property.class)).orElseThrow(() -> new Unsupported("A joined value: " + path.getLast())));
        repository.tables.add(constant(other));
        return new Header(joinedName(column), "multiset(select(" + value + ").from(" + constant(other) + ").where(" + constant(other) + "."
                + constant(other.column(link.get()).orElseThrow()) + ".eq(" + constant(relational.table(shown)) + ".ID)).orderBy(" + value + collate(path.getLast().as(Property.class)) + "))\n\t\t\t\t\t.convertFrom(values -> String.join(\""
                + escape(string(column, JOINED_BY)) + "\", values.getValues(" + value + ")))");
    }

    private String joinedName(Resource column) {
        return camel(relational.tableOf(Rdf.inverse(list(column, SH_PATH).getFirst()).orElseThrow()).name());
    }

    private String condition(Resource view, Resource shown) {
        var table = relational.table(shown);
        var method = view.hasProperty(SEARCH_MATCH, STARTS_WITH) ? "startsWithIgnoreCase" : "containsIgnoreCase";
        return list(view, SEARCH_ON).stream().map(path -> constant(table) + "." + constant(own(table, path)) + "." + method + "(text)")
                .reduce((one, two) -> one + ".or(" + two + ")").orElseThrow(() -> new Unsupported("app:searchText without app:searchOn: " + view));
    }

    // --- the details ---

    Details details(Resource details) {
        Relational.onlyKnown(details, DETAILS_TERMS);
        var shown = required(details, SHOWS).asResource();
        var entity = entity(shown);
        repository(shown).found = true;
        var used = new Used();
        used.add(shown);
        used.types.add(shown);
        var ids = Map.of(idName(shown), entity.variable() + ".id()");
        var parts = list(details, PART).stream().map(part -> cards(part.asResource(), entity, ids, used)).toList();
        var fields = list(details, COLUMN).stream().map(column -> textOf(shown, entity.variable(), column(column))).toList();
        if (parts.stream().map(part -> part.card().variable()).distinct().count() < parts.size())
            throw new Unsupported("Two parts of a page with rows of one entity: not generated yet (" + details + ")");
        return new Details(names.feature(details), names.name(details), route(details), label(details), loaded(shown, Optional.empty()), fields,
                links(details, VIEW_ACTION, ids), parts, used.beans(), used.imports(), used.dates || fields.stream().anyMatch(field -> field.startsWith("DATE.")));
    }

    // The rows that belong to the row of the page: each is a card, with its first value as the title.
    private Cards cards(Resource part, Entity above, Map<String, String> ids, Used used) {
        Relational.onlyKnown(part, CARD_TERMS);
        var shown = linked(part);
        var entity = entity(shown);
        used.add(shown);
        used.types.add(shown);
        var all = new LinkedHashMap<>(ids);
        all.put(idName(shown), entity.variable() + ".id()");
        var columns = list(part, COLUMN).stream().map(PageReader::column).toList();
        var parts = list(part, PART).stream().map(line -> lines(line.asResource(), entity, used)).toList();
        var fields = columns.stream().skip(1).map(column -> named(shown, entity.variable(), column)).toList();
        used.dates |= fields.stream().anyMatch(field -> field.contains("DATE."));
        return new Cards(text(part, RDFS.label), rowsOf(part, above), new Card(entity.name(), entity.variable(), textOf(shown, entity.variable(), columns.getFirst()),
                fields, links(part, ROW_ACTION, all), parts, above.name() + " " + above.variable() + ", " + entity.name() + " " + entity.variable()),
                text(part, EMPTY_TEXT));
    }

    // The rows that belong to a card or to the target of a form: each is one line.
    private Lines lines(Resource part, Entity above, Used used) {
        Relational.onlyKnown(part, LINE_TERMS);
        var shown = linked(part);
        var entity = entity(shown);
        used.add(shown);
        var line = list(part, COLUMN).stream().map(column -> textOf(shown, entity.variable(), column(column))).collect(Collectors.joining(" + \" — \" + "));
        used.dates |= line.contains("DATE.");
        return new Lines(text(part, RDFS.label), rowsOf(part, above), entity.variable(), line, text(part, EMPTY_TEXT));
    }

    private Resource linked(Resource part) {
        return Rdf.entityOf(model, required(part, THROUGH).asResource()).orElseThrow(() -> new Unsupported("app:through a property of no entity: " + part));
    }

    // The call that reads the rows of a part, in its order.
    private String rowsOf(Resource part, Entity above) {
        var through = required(part, THROUGH).as(Property.class);
        var shown = linked(part);
        var column = own(relational.table(shown), through);
        var method = "findBy" + upperFirst(camel(column.name()).replaceAll("Id$", ""));
        var linked = new Linked(method, above.variable() + "Id", constant(relational.table(shown)) + "." + constant(column), order(part, shown));
        var other = repository(shown).linked.put(method, linked);
        if (other != null && !other.equals(linked)) throw new Unsupported("Two orders for the rows of " + through);
        return bean(shown).name() + "." + method + "(" + above.variable() + ".id())";
    }

    // --- the form ---

    FormPage form(Resource action) {
        Relational.onlyKnown(action, FORM_TERMS);
        var created = resource(action, CREATES).orElseThrow(() -> new Unsupported("An action with inputs that creates no row: not generated yet (" + action + ")"));
        var shown = required(created, CLASS).asResource();
        var entity = entity(shown);
        var target = resource(action, TARGET);
        var inputs = list(action, INPUT).stream().map(input -> input.as(Property.class)).toList();
        var links = links(action, string(created, VARIABLE), shown, inputs);
        var ids = new LinkedHashMap<String, String>();
        var loaded = new ArrayList<Loaded>();
        var used = new Used();
        used.add(shown);
        resource(action, UNDER).ifPresent(link -> {
            var under = ofShape(model, link, SH_CLASS).orElseThrow().asResource();
            loaded.add(loaded(under, Optional.empty()));
            ids.put(idName(under), entity(under).variable() + ".id()");
            repository(under).found = true;
            used.add(under);
            used.types.add(under);
        });
        target.ifPresent(row -> {
            var only = resource(action, UNDER).map(link -> "row." + component(row, link.as(Property.class)) + "().equals("
                    + entity(ofShape(model, link, SH_CLASS).orElseThrow().asResource()).variable() + ".id())");
            loaded.add(loaded(row, only));
            ids.put(idName(row), entity(row).variable() + ".id()");
            repository(row).found = true;
            used.add(row);
            used.types.add(row);
        });
        var repository = repository(shown);
        var fields = inputs.stream().map(input -> field(input, shown, repository)).toList();
        var uniques = fields.stream().flatMap(field -> field.unique().stream()).toList();
        if (uniques.size() > 1) throw new Unsupported("Two inputs with app:uniqueWithin in one form: not generated yet (" + action + ")");
        var unique = uniques.stream().findFirst();
        if (unique.isPresent()) repository.insertUnlessTaken = true;
        else repository.insert = true;
        if (!relational.constraints(relational.table(shown)).isEmpty())
            throw new Unsupported("A form for an entity with a SHACL-SPARQL constraint: not generated yet (" + shown + ")");
        var parts = list(action, PART).stream().map(part -> lines(part.asResource(), entity(target.orElseThrow()), used)).toList();
        var texts = list(action, COLUMN).stream().map(column -> named(target.orElseThrow(), entity(target.orElseThrow()).variable(), column(column))).toList();
        var targetId = target.map(row -> entity(row).variable() + ".id()").orElse("");
        var given = entity.components().stream().filter(component -> links.contains(component.name())).toList();
        var form = new Form(names.feature(action), entity.name() + "Form", entity, choiceImports(entity, fields), fields,
                fields.stream().flatMap(field -> field.length().stream()).distinct().toList(), given,
                entity.components().stream().map(component -> component.name().equals("id") ? "null"
                        : links.contains(component.name()) ? component.name() : "entered." + component.name() + "()").collect(Collectors.joining(", ")));
        var arguments = fields.stream().flatMap(field -> Stream.concat(
                field.isChoice() ? Stream.of("this." + bean(shown).name() + ".findAll" + upperFirst(camel(relational.table(ofShape(model, inputs.get(fields.indexOf(field)), SH_CLASS).orElseThrow().asResource()).name())) + "()") : Stream.empty(),
                field.unique().stream().map(rule -> field.name() + " -> this." + bean(shown).name() + ".is" + upperFirst(field.name()) + "Taken(" + field.name() + ", " + targetId + ")"))).toList();
        return new FormPage(names.feature(action), names.name(action), route(action), label(action), text(action, SUBMIT_TEXT).orElse(label(action)), form,
                loaded, texts, parts, bean(shown), used.beans(), used.imports(), arguments, given.stream().map(link -> targetId).collect(Collectors.joining(", ")),
                text(action, REFUSED_TEXT), resource(action, CONFIRMATION).map(this::confirmation), after(action, NEXT, shown, target, unique.isPresent()), after(action, CANCEL, null, target, false),
                unique, used.dates || texts.stream().anyMatch(field -> field.contains("DATE.")));
    }

    private static List<Import> choiceImports(Entity entity, List<Field> fields) {
        return Stream.concat(Stream.of(entity.name()), fields.stream().filter(Field::isChoice).map(Field::type)).distinct().sorted()
                .map(type -> new Import(entity.feature(), type)).toList();
    }

    private String confirmation(Resource confirmation) {
        if (confirmation.hasProperty(SH_SELECT)) throw new Unsupported("A confirmation of a form with a query: not generated yet (" + label(confirmation) + ")");
        return label(confirmation);
    }

    // The effect inserts one row: each input is the value of its own property, and a link is to the target. The
    // names of the links in the record.
    private List<String> links(Resource action, String variable, Resource shown, List<Property> inputs) {
        var update = UpdateFactory.create(string(action, EFFECT)).getOperations();
        if (update.size() != 1 || !(update.getFirst() instanceof UpdateModify modify) || modify.hasDeleteClause()
                || !(modify.getWherePattern() instanceof ElementGroup where) || !where.isEmpty())
            throw new Unsupported("The effect of a form that is not one INSERT without conditions: not generated yet (" + action + ")");
        var written = new LinkedHashSet<Property>();
        var links = new ArrayList<String>();
        for (var quad : modify.getInsertQuads()) {
            var property = model.createProperty(quad.getPredicate().getURI());
            var isRow = isVariable(quad.getSubject(), variable);
            if (isRow && property.equals(RDF.type) && quad.getObject().equals(shown.asNode())) continue;
            if (isRow && isVariable(quad.getObject(), "this")) links.add(component(shown, property));
            else if (!isRow || !inputs.contains(property) || !isVariable(quad.getObject(), property.getLocalName()))
                throw new Unsupported("A statement of the effect of a form that is not an input or the target: " + property + " of " + action);
            written.add(property);
        }
        relational.table(shown).columns().stream().filter(column -> !written.contains(column.property())).findFirst().ifPresent(column -> {
            throw new Unsupported("The effect of " + action + " gives no value to " + column.property());
        });
        return links;
    }

    private static boolean isVariable(Node node, String name) {
        return node.isVariable() && node.getName().equals(name);
    }

    // A field with its rules. A rule needs a message; of two that are broken, the first message in the alphabet is
    // shown, as the reference engine does.
    private Field field(Property input, Resource shown, Repository repository) {
        var table = relational.table(shown);
        var column = own(table, input);
        var name = component(shown, input);
        var required = "";
        var rules = new ArrayList<Rule>();
        Optional<Length> length = Optional.empty();
        Optional<Unique> unique = Optional.empty();
        for (var shape : subjects(model, SH_PATH, input).filter(shape -> model.contains(null, SH_PROPERTY, shape)).toList()) {
            Relational.onlyKnown(shape, INPUT_TERMS);
            for (var term : List.of(SH_MIN_COUNT, SH_MAX_LENGTH, SH_PATTERN, NOT_AFTER, UNIQUE_WITHIN))
                if (shape.hasProperty(term) && !shape.hasProperty(SH_MESSAGE)) throw new Unsupported("A rule of an input without sh:message: " + input);
            var message = text(shape, SH_MESSAGE).orElse("");
            if (shape.hasProperty(SH_MIN_COUNT)) required = message;
            if (shape.hasProperty(SH_MAX_LENGTH)) {
                length = Optional.of(new Length(names.mapped(input, LENGTH_NAME).orElse(constant(column) + "_LENGTH"), shape.getProperty(SH_MAX_LENGTH).getInt()));
                rules.add(new Rule("value.length() <= " + length.get().constant(), message));
            }
            if (shape.hasProperty(SH_PATTERN)) rules.add(new Rule("Pattern.compile(\"" + escape(string(shape, SH_PATTERN)) + "\").matcher(value).find()", message));
            if (shape.hasProperty(NOT_AFTER)) rules.add(new Rule("!value.isAfter(LocalDate.now())", message));
            if (shape.hasProperty(UNIQUE_WITHIN)) {
                var group = own(table, shape.getPropertyResourceValue(UNIQUE_WITHIN).as(Property.class));
                var parameter = name + "Taken";
                unique = Optional.of(new Unique(parameter, message, upperFirst(name)));
                rules.add(new Rule("!" + parameter + ".test(value)", message));
                repository.taken.add(new Taken("is" + upperFirst(name) + "Taken", name, type(column), camel(group.name()),
                        constant(table) + "." + constant(group) + ".eq(" + camel(group.name()) + ").and(" + constant(table) + "." + constant(column)
                                + (shape.hasLiteral(IGNORE_CASE, true) ? ".equalIgnoreCase(" : ".eq(") + name + "))"));
            }
        }
        if (required.isEmpty()) throw new Unsupported("An input that can be empty: not generated yet (" + input + ")");
        rules.sort(Comparator.comparing(Rule::message));
        var type = type(column);
        var shape = column.reference() ? "choice" : type.equals("LocalDate") ? "date" : type.equals("String") ? "text" : "";
        if (shape.isEmpty()) throw new Unsupported("A field for a value of the type " + type + ": not generated yet (" + input + ")");
        if (column.reference()) choices(column.target().orElseThrow(), repository);
        return new Field(name, Rdf.propertyName(model, input), type, shape,
                shape.equals("choice") ? "ComboBox<" + type + ">" : shape.equals("date") ? "DatePicker" : "TextField",
                column.target().map(this::displayed), required,
                ofShape(model, input, TRIMMED).isPresent(), ofShape(model, input, SH_DEFAULT_VALUE).isPresent(), length, rules, unique);
    }

    // The rows that a person can choose from, by the property that names them.
    private void choices(Resource shown, Repository repository) {
        var table = relational.table(shown);
        var by = required(shown, DISPLAYED_BY).as(Property.class);
        var choices = new Choices("findAll" + upperFirst(camel(table.name())), entity(shown), constant(table) + "." + constant(own(table, by)) + collate(by));
        if (!repository.choices.contains(choices)) repository.choices.add(choices);
    }

    // The name that a choice shows: the component of its app:displayedBy.
    private String displayed(Resource shown) {
        return component(shown, required(shown, DISPLAYED_BY).as(Property.class));
    }

    // The address of the page after the form; the row that it shows is the new one, the target, or the row that the target links to.
    private String after(Resource action, Property term, Resource created, Optional<Resource> target, boolean refusable) {
        var page = resource(action, term).orElseThrow(() -> new Unsupported("A form without app:" + term.getLocalName() + ": not generated yet (" + action + ")"));
        var shown = resource(page, SHOWS).orElseThrow();
        if (page.hasProperty(RDF.type, VIEW)) return path(page, Map.of());
        if (shown.equals(created)) return path(page, Map.of(idName(shown), refusable ? "id.orElseThrow()" : "id"));
        var row = target.orElseThrow(() -> new Unsupported("No row for the page after " + action));
        var variable = entity(row).variable();
        return path(page, Map.of(idName(shown), shown.equals(row) ? variable + ".id()"
                : variable + "." + component(row, Rdf.link(model, row, shown).orElseThrow(() -> new Unsupported("No row for the page after " + action))) + "()"));
    }

    // --- addresses ---

    // The address of a page: that of the mapping, or one from the names of the model. ":holderId" is the key of a Holder.
    String route(Resource part) {
        return names.mapped(part, ROUTE).orElseGet(() -> {
            var name = ApplicationReader.route(label(part));
            if (part.hasProperty(RDF.type, VIEW)) return name;
            var shown = resource(part, SHOWS).or(() -> resource(part, TARGET));
            var under = resource(part, UNDER).map(link -> ofShape(model, link, SH_CLASS).orElseThrow().asResource());
            return Stream.concat(Stream.of(under, shown).flatMap(Optional::stream).map(row -> relational.table(row).name() + "/:" + idName(row)),
                    part.hasProperty(RDF.type, DETAILS) ? Stream.empty() : Stream.of(name)).collect(Collectors.joining("/"));
        });
    }

    // The address as Java, with the value of each key.
    private String path(Resource part, Map<String, String> ids) {
        var java = Pattern.compile(":(\\w+)").matcher(route(part)).replaceAll(key -> {
            var value = ids.get(key.group(1));
            if (value == null) throw new Unsupported("The address " + route(part) + " needs " + key.group(1) + ", which the page before it does not have");
            return "\" + " + value + " + \"";
        });
        return ("\"" + java + "\"").replace(" + \"\"", "");
    }

    private List<Link> links(Resource part, Property term, Map<String, String> ids) {
        return resources(part, term).stream().map(action -> new Link(label(action), path(action, ids))).toList();
    }

    private Loaded loaded(Resource shown, Optional<String> only) {
        var entity = entity(shown);
        return new Loaded(entity.name(), entity.variable(), idName(shown), bean(shown).name(), only,
                text(shown, NOT_FOUND_TEXT).orElseThrow(() -> new Unsupported("A page of " + shown + ", which has no app:notFoundText")));
    }

    // --- records ---

    private Entity entity(Resource shown) {
        var name = names.name(shown);
        var known = records.get(name);
        if (known != null) return known;
        var table = relational.table(shown);
        var feature = shown.hasProperty(FEATURE) ? names.feature(shown) : featureOfTheLinkTo(shown);
        if (!SourceVersion.isName(lowerFirst(name))) throw new Unsupported("The name of an entity that is not a name in Java: " + name);
        var tables = new ArrayList<>(List.of(constant(table)));
        var from = new StringBuilder(constant(table));
        var components = new ArrayList<>(List.of(new Component("id", key(), constant(table) + ".ID", constant(table) + ".ID", "")));
        for (var column : table.columns()) {
            var place = constant(table) + "." + constant(column);
            var component = component(shown, column.property());
            var isRecord = column.reference() && isChoice(column.target().orElseThrow());
            if (isRecord) {
                var inner = entity(column.target().orElseThrow());
                if (!inner.feature().equals(feature)) throw new Unsupported("A choice of two features: " + inner.name());
                tables.addAll(inner.tables());
                from.append(".join(").append(inner.from()).append(").on(").append(place).append(".eq(").append(inner.table()).append(".ID))");
                components.add(new Component(component, inner.name(), selected(inner), place, component + "().id()"));
            } else {
                components.add(new Component(component, type(column), place, place, component + "()"));
            }
        }
        var derived = table.derived().stream().map(value -> new Derived(camel(value.name()), concatenation(value.construct(), shown))).toList();
        var entity = new Entity(feature, name, constant(table), from.toString(), List.copyOf(components), derived,
                components.stream().anyMatch(component -> component.type().equals("LocalDate")), List.copyOf(tables));
        records.put(name, entity);
        return entity;
    }

    static String selected(Entity entity) {
        return "row(" + entity.components().stream().map(Component::select).collect(Collectors.joining(", ")) + ").mapping(" + entity.name() + "::new)";
    }

    private static boolean isChoice(Resource entity) {
        return entity.hasProperty(RDF.type, EXTERNAL);
    }

    // An external entity has no feature: its record is beside the first entity that links to it.
    private String featureOfTheLinkTo(Resource shown) {
        return subjects(model, SH_CLASS, shown).flatMap(shape -> subjects(model, SH_PROPERTY, shape)).flatMap(shape -> resources(shape, SH_TARGET_CLASS).stream())
                .filter(entity -> entity.hasProperty(FEATURE)).map(names::feature).sorted().findFirst()
                .orElseThrow(() -> new Unsupported("An external entity that no entity links to: " + shown));
    }

    // A calculated value: the texts that a CONCAT of the rule joins, each a property of the row or a fixed text.
    private String concatenation(String construct, Resource shown) {
        var rule = TextRule.of(model, construct).orElseThrow(() -> new Unsupported("A calculated value of a page that is not a CONCAT: not generated yet (" + shown + ")"));
        return rule.parts().stream().map(part -> part.property().map(property -> {
            if (!own(relational.table(shown), property).required()) throw new Unsupported("A CONCAT of a value that can be missing: not generated yet (" + property + ")");
            return component(shown, property);
        }).orElse("\"" + escape(part.text()) + "\"")).collect(Collectors.joining(" + "));
    }

    // The name of a property in the record: that of its column; a link has the name of its key.
    private String component(Resource shown, Property property) {
        var column = own(relational.table(shown), property);
        var name = camel(column.name());
        return column.reference() && isChoice(column.target().orElseThrow()) ? name.replaceAll("Id$", "") : name;
    }

    // --- texts ---

    // A value of a row as a text: its own property, a calculated value, or a property of a record inside it.
    private String textOf(Resource shown, String row, Resource column) {
        var path = Rdf.steps(column.getProperty(SH_PATH).getObject());
        var table = relational.table(shown);
        var derived = path.size() == 1 ? table.derived(path.getFirst()) : Optional.<Relational.Derived>empty();
        if (derived.isPresent()) return row + "." + camel(derived.get().name()) + "()";
        var first = own(table, path.getFirst());
        if (!first.required()) throw new Unsupported("A value that can be missing on a page: not generated yet (" + first.property() + ")");
        var value = row + "." + component(shown, path.getFirst()) + "()";
        var last = first;
        if (path.size() == 2 && first.reference() && isChoice(first.target().orElseThrow())) {
            last = own(relational.table(first.target().orElseThrow()), path.getLast());
            value += "." + component(first.target().orElseThrow(), path.getLast()) + "()";
        } else if (path.size() > 1) {
            throw new Unsupported("A path on a page that is not a property of a choice: " + columnName(column));
        }
        return switch (type(last)) {
            case "String" -> value;
            case "LocalDate" -> {
                if (datePattern().isEmpty()) throw new Unsupported("A date on a page, but the model has no app:datePattern");
                yield "DATE.format(" + value + ")";
            }
            default -> throw new Unsupported("A value on a page that is not a text or a date: not generated yet (" + last.property() + ")");
        };
    }

    // "Kind: " + item.kind().name()
    private String named(Resource shown, String row, Resource column) {
        return "\"" + escape(columnName(column)) + ": \" + " + textOf(shown, row, column);
    }

    private static Resource column(RDFNode column) {
        Relational.onlyKnown(column.asResource(), COLUMN_TERMS);
        return column.asResource();
    }

    private String columnName(Resource column) {
        return text(column, SH_NAME).orElseGet(() -> Rdf.propertyName(model, Rdf.steps(column.getProperty(SH_PATH).getObject()).getLast()));
    }

    // --- columns ---

    // The order, with the key as its last value: the key grows with each row that is stored (app:recorded).
    private String order(Resource part, Resource shown) {
        var table = relational.table(shown);
        var keys = list(part, ORDER_BY).stream().map(RDFNode::asResource)
                .peek(key -> Relational.onlyKnown(key, Set.of(SH_PATH)))
                .map(key -> key.getPropertyResourceValue(SH_PATH).as(Property.class)).toList();
        if (keys.contains(RECORDED) && keys.indexOf(RECORDED) < keys.size() - 1) throw new Unsupported("app:recorded is not the last value of an order: " + part);
        return Stream.concat(keys.stream().filter(key -> !key.equals(RECORDED)).map(key -> constant(table) + "." + constant(own(table, key)) + collate(key)),
                Stream.of(constant(table) + ".ID")).collect(Collectors.joining(", "));
    }

    // The order of the model for a text, which does not depend on the database: the collation that PostgreSQL has for it.
    private String collate(Property property) {
        if (!own(relational.tableOf(property), property).datatype().equals(Optional.of(XSD.xstring.getURI()))) return "";
        if (values(model, COLLATION).noneMatch(UNICODE_ROOT::equals)) throw new Unsupported("An order of texts, but the model has no app:collation app:unicodeRoot");
        return ".collate(\"" + MigrationGenerator.UNICODE_ROOT_COLLATION + "\")";
    }

    private static Column own(Table table, RDFNode property) {
        return table.column(property.as(Property.class)).orElseThrow(() -> new Unsupported("Not a property that " + table.name() + " stores: " + property));
    }

    private String type(Column column) {
        if (column.reference()) return isChoice(column.target().orElseThrow()) ? names.name(column.target().orElseThrow()) : key();
        var datatype = column.datatype().orElseThrow();
        return switch (datatype.substring(datatype.indexOf('#') + 1)) {
            case "string" -> "String";
            case "date" -> "LocalDate";
            default -> throw new Unsupported("A value of a page: " + datatype);
        };
    }

    String idName(Resource entity) {
        return lowerFirst(names.name(entity)) + "Id";
    }

    private static String constant(Table table) {
        return table.name().toUpperCase(Locale.ROOT);
    }

    private static String constant(Column column) {
        return column.name().toUpperCase(Locale.ROOT);
    }

    // first_name: firstName
    private static String camel(String name) {
        return Pattern.compile("_(\\w)").matcher(name).replaceAll(letter -> letter.group(1).toUpperCase(Locale.ROOT));
    }

    // --- settings and helpers ---

    private String key() {
        return setting(KEY_TYPE).orElse("Long");
    }

    private Optional<String> datePattern() {
        return values(model, DATE_PATTERN).findFirst().map(pattern -> pattern.asLiteral().getString());
    }

    private Optional<String> setting(Property term) {
        return relational.setting(term).map(value -> value.asLiteral().getString());
    }

    private Repository repository(Resource shown) {
        return repositories.computeIfAbsent(shown, entity -> new Repository(entity(entity), key()));
    }

    private Bean bean(Resource shown) {
        repository(shown);
        var name = entity(shown).name() + "Repository";
        return new Bean(name, lowerFirst(name));
    }

    private static RDFNode required(Resource part, Property property) {
        return Optional.ofNullable(part.getProperty(property)).orElseThrow(() -> new Unsupported(part + " has no app:" + property.getLocalName())).getObject();
    }

    // The entities that a page reads; types: those whose record it names.
    private final class Used {

        private final Set<Resource> entities = new LinkedHashSet<>();
        private final Set<Resource> types = new LinkedHashSet<>();
        private boolean dates;

        void add(Resource entity) {
            entities.add(entity);
        }

        List<Bean> beans() {
            return entities.stream().map(PageReader.this::bean).toList();
        }

        List<Import> imports() {
            return Stream.concat(types.stream().map(PageReader.this::entity).map(entity -> new Import(entity.feature(), entity.name())),
                    entities.stream().map(PageReader.this::entity).map(entity -> new Import(entity.feature(), entity.name() + "Repository"))).sorted(Comparator.comparing(Import::feature).thenComparing(Import::type)).toList();
        }
    }
}

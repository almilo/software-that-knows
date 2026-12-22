package org.softwarethatknows.app.booklibrary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Engine;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Vocabulary;

// The Book Library model, run by the reference engine on the test data of the tutorial's finished
// application (tutorial-data.ttl). For UC-001 to UC-003, each test has the name and the expectation
// of a test there (UC001SearchCatalogTest, UC002BorrowBookTest, UC003ReturnBookTest). The generated
// stacks must decide all of them in the same way.
class BookLibraryModelTest {

    static final String LIB = "https://example.org/book-library#";
    static final String D = "https://example.org/data#";
    // The module runs in domains/book-library/engine-tests.
    static final Path VOCABULARY = Path.of("../../../core/vocabulary/app.ttl");
    static final Path MODEL = Path.of("../model/book-library.ttl");
    static final String TEST_DATA = "../data/tutorial-data.ttl";
    static final Knowledge KNOWLEDGE = Knowledge.load(VOCABULARY, MODEL);
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 9, 0);

    static final Resource LIBRARIAN = data("user-librarian");
    static final Resource ALICE = data("user-911"), BOB = data("user-912"), CARLA = data("user-913"), DORA = data("user-921");

    Engine engine;

    @BeforeEach
    void start() {
        engine = new Engine(KNOWLEDGE, load(TEST_DATA));
    }

    @Test
    void theTestDataKeepsEveryInvariant() {
        assertEquals(List.of(), engine.violations());
    }

    @Nested
    class UC001SearchCatalog {

        @Test
        void catalog_shows_the_columns_title_author_isbn_and_available_copies() {
            assertEquals(List.of("Title", "Author", "ISBN", "Available Copies"), catalog(ALICE, "").columns());
        }

        @Test
        void catalog_lists_all_books_sorted_by_title_then_author_then_isbn() {
            var isbns = isbns(catalog(ALICE, ""));
            var expected = List.of("9780132350884", "9780321125217", "9780321278654", "9780134757599",
                    "9780201485677", "9780201616224", "9780135957059", "9780131177055");
            assertEquals(expected, isbns.stream().filter(expected::contains).toList());
        }

        @Test
        void first_row_shows_title_author_isbn_and_available_copies() {
            assertEquals(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
                    catalog(ALICE, "").rows().getFirst().values());
        }

        @Test
        void available_copies_are_the_copies_minus_the_active_loans_only() {
            assertEquals(2, available(data("book-908")));
            assertEquals(4, available(data("book-907")));
        }

        @Test
        void book_without_an_available_copy_stays_in_the_list_and_shows_zero() {
            assertTrue(isbns(catalog(ALICE, "")).contains("9780321125217"));
            assertEquals(0, available(data("book-906")));
        }

        @Test
        void search_term_matches_the_title() {
            assertEquals(List.of("9780132350884", "9780131177055"), isbns(catalog(ALICE, "code")));
        }

        @Test
        void search_term_matches_the_author_ignoring_case() {
            assertEquals(List.of("9780134757599", "9780201485677"), isbns(catalog(ALICE, "FOWLER")));
        }

        @Test
        void search_term_matches_a_part_of_the_isbn() {
            assertEquals(List.of("Domain-Driven Design"), titles(catalog(ALICE, "0321125217")));
        }

        @Test
        void spaces_before_and_after_the_search_term_are_ignored() {
            assertEquals(List.of("9780134757599", "9780201485677"), isbns(catalog(ALICE, "  fowler  ")));
        }

        @Test
        void matching_books_are_listed_in_the_same_order() {
            assertEquals(List.of("9780132350884", "9780134757599", "9780201485677"), isbns(catalog(ALICE, "Martin")));
        }

        @Test
        void empty_catalog_shows_the_message() {
            var accounts = ModelFactory.createDefaultModel();
            var all = load(TEST_DATA);
            all.listSubjectsWithProperty(RDF.type, lib("Account")).forEach(a -> accounts.add(all.listStatements(a, null, (RDFNode) null)));
            var table = new Engine(KNOWLEDGE, accounts).view(lib("SearchCatalog"), ALICE, "");
            assertEquals(List.of(), table.rows());
            assertEquals("The catalog contains no books yet.", table.emptyMessage());
        }

        @Test
        void search_without_a_match_shows_the_message_instead_of_the_list() {
            var table = catalog(ALICE, "no such book");
            assertEquals(List.of(), table.rows());
            assertEquals("No books match your search.", table.emptyMessage());
        }

        @Test
        void clearing_the_search_term_lists_all_books() {
            assertEquals(catalog(ALICE, null).rows().size(), catalog(ALICE, "").rows().size());
        }

        @Test
        void search_term_of_only_spaces_lists_all_books() {
            assertEquals(catalog(ALICE, "").rows().size(), catalog(ALICE, "   ").rows().size());
        }

        // I-Collation: the Unicode root collation. Accents are a secondary difference, so "Ölberg"
        // comes before "Zen"; with case ignored, the same title in other case lets the author decide.
        @Test
        void titles_are_ordered_by_the_unicode_root_collation() {
            var model = load(TEST_DATA);
            book(model, "book-951", "Zen and the Art of Motorcycle Maintenance", "Robert M. Pirsig", "9780060839871");
            book(model, "book-952", "Ölberg", "Anna Weiss", "9783161484100");
            book(model, "book-953", "clean code", "Aaron Able", "9780306406157");
            engine = new Engine(KNOWLEDGE, model);
            assertEquals(List.of(), engine.violations());
            var titles = titles(catalog(ALICE, ""));
            assertTrue(titles.indexOf("Ölberg") < titles.indexOf("Zen and the Art of Motorcycle Maintenance"));
            assertEquals(titles.indexOf("Clean Code") - 1, titles.indexOf("clean code"));
        }

        @Test
        void signed_in_librarian_reaches_the_catalog() {
            assertEquals(catalog(ALICE, "").rows().size(), catalog(LIBRARIAN, "").rows().size());
        }
    }

    @Nested
    class UC002BorrowBook {

        @Test
        void member_borrows_a_book_with_an_available_copy() {
            var outcome = borrow(ALICE, data("book-902"));
            assertEquals(Engine.Status.DONE, outcome.status());
            assertEquals(List.of("You borrowed The Pragmatic Programmer."), outcome.messages());
            assertEquals(1, available(data("book-902")));
            var loan = outcome.created().get("loan");
            assertTrue(engine.data().contains(loan, prop("member"), data("member-911")));
            assertTrue(engine.data().contains(loan, prop("borrowedAt"),
                    ResourceFactory.createTypedLiteral("2026-12-20T09:00:00", org.apache.jena.datatypes.xsd.XSDDatatype.XSDdateTime)));
        }

        @Test
        void borrowing_a_book_without_an_available_copy_is_rejected() {
            var before = engine.data().size();
            var outcome = borrow(ALICE, data("book-906"));
            assertEquals(List.of("All copies of Domain-Driven Design are on loan."), outcome.messages());
            assertEquals(before, engine.data().size());
        }

        @Test
        void borrowing_a_book_the_member_already_has_is_rejected() {
            assertEquals(List.of("You already have The Mythical Man-Month at home."), borrow(CARLA, data("book-916")).messages());
        }

        @Test
        void member_with_five_active_loans_cannot_borrow_a_sixth_book() {
            assertEquals(List.of("You have five books at home. Return one before you borrow another."),
                    borrow(BOB, data("book-902")).messages());
        }

        @Test
        void a_librarian_cannot_borrow() {
            assertThrows(Engine.Denied.class, () -> borrow(LIBRARIAN, data("book-902")));
        }

        // OQ-017: not a flow; the call is an error.
        @Test
        void an_account_without_a_member_record_is_an_error() {
            var model = load(TEST_DATA);
            model.add(data("user-999"), RDF.type, lib("Account"))
                    .add(data("user-999"), prop("username"), "nomember")
                    .add(data("user-999"), prop("password"), "x")
                    .add(data("user-999"), prop("role"), lib("memberRole"));
            var other = new Engine(KNOWLEDGE, model);
            assertThrows(Engine.PreconditionFailed.class,
                    () -> other.act(lib("BorrowBook"), data("user-999"), data("book-902"), Map.of(), NOW));
        }
    }

    @Nested
    class UC003ReturnBook {

        @Test
        void return_view_lists_the_active_loans_of_the_member_with_title_author_and_borrowing() {
            var table = engine.view(lib("ReturnBooks"), DORA, "");
            assertEquals(List.of("Title", "Author", "Borrowed"), table.columns());
            assertEquals(
                    List.of(List.of("Specification by Example", "Gojko Adzic", "2026-09-10T11:00:00"),
                            List.of("User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00")),
                    table.rows().stream().map(Engine.Row::values).toList());
        }

        @Test
        void member_returns_a_book() {
            var outcome = act("ReturnBook", DORA, data("loan-921"), Map.of());
            assertEquals(List.of("You returned Specification by Example."), outcome.messages());
            assertEquals(List.of("User Story Mapping"), titles(engine.view(lib("ReturnBooks"), DORA, "")));
            assertTrue(engine.derived().contains(data("loan-921"), Vocabulary.IN, lib("Returned")));
            assertEquals(1, available(data("book-921")));
        }

        @Test
        void after_the_return_the_member_can_borrow_the_book_again() {
            act("ReturnBook", DORA, data("loan-921"), Map.of());
            assertEquals(List.of("You borrowed Specification by Example."), borrow(DORA, data("book-921")).messages());
        }

        @Test
        void member_without_an_active_loan_sees_the_message() {
            var table = engine.view(lib("ReturnBooks"), ALICE, "");
            assertEquals(List.of(), table.rows());
            assertEquals("You have no books at home.", table.emptyMessage());
        }

        // BR-002: the loan of another member is not found, as in LoanService.returnBook.
        @Test
        void the_loan_of_another_member_is_not_found() {
            assertThrows(Engine.NotFound.class, () -> act("ReturnBook", ALICE, data("loan-921"), Map.of()));
        }

        @Test
        void a_returned_loan_is_not_found() {
            assertThrows(Engine.NotFound.class, () -> act("ReturnBook", DORA, data("loan-923"), Map.of()));
        }
    }

    // --- helpers ---

    Engine.Table catalog(Resource account, String search) {
        return engine.view(lib("SearchCatalog"), account, search);
    }

    Engine.Outcome borrow(Resource account, Resource book) {
        return act("BorrowBook", account, book, Map.of());
    }

    static void book(Model model, String name, String title, String author, String isbn) {
        model.add(data(name), RDF.type, lib("Book"))
                .add(data(name), prop("title"), title)
                .add(data(name), prop("author"), author)
                .add(data(name), prop("isbn"), isbn)
                .addLiteral(data(name), prop("copies"), ResourceFactory.createTypedLiteral("1", org.apache.jena.datatypes.xsd.XSDDatatype.XSDinteger));
    }

    Engine.Outcome act(String action, Resource account, Resource target, Map<String, RDFNode> inputs) {
        return engine.act(lib(action), account, target, inputs, NOW);
    }

    int available(Resource book) {
        return engine.derived().getRequiredProperty(book, prop("availableCopies")).getInt();
    }

    static Model load(String file) {
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, file);
        return model;
    }

    static List<String> titles(Engine.Table table) {
        return table.rows().stream().map(r -> r.values().getFirst()).toList();
    }

    static List<String> isbns(Engine.Table table) {
        return table.rows().stream().map(r -> r.values().get(2)).toList();
    }

    static Resource lib(String name) {
        return ResourceFactory.createResource(LIB + name);
    }

    static Property prop(String name) {
        return ResourceFactory.createProperty(LIB, name);
    }

    static Resource data(String name) {
        return ResourceFactory.createResource(D + name);
    }
}

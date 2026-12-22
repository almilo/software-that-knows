package ai.unified.process.demo.book.library;

import ai.unified.process.demo.book.library.catalog.domain.SearchCatalogFilter;
import ai.unified.process.demo.book.library.catalog.domain.SearchCatalogQuery;
import ai.unified.process.demo.book.library.core.model.ActionRefusedException;
import ai.unified.process.demo.book.library.core.model.NotFoundException;
import ai.unified.process.demo.book.library.core.model.PreconditionFailedException;
import ai.unified.process.demo.book.library.loan.domain.BorrowBookService;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookFilter;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookQuery;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookService;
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
 * Generated from the scenarios of the knowledge model by ScenarioTestGenerator. Do not
 * change it here: change the scenarios or the model, and generate again.
 * <p>
 * The expected results are the results of the reference engine for the same steps on the
 * same test data: the stack must decide as the model does. The rows of a view are
 * compared without their id; "{now}" is a time that the stack wrote during the test. A
 * refused action shows one of the messages of the engine.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ModelScenariosTest {

	// Each table after the tables it refers to.
	private static final List<String> TABLES = List.of("app_user", "book", "member", "loan");

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private UserDetailsService users;

	@Autowired
	private SearchCatalogQuery searchCatalogQuery;

	@Autowired
	private BorrowBookService borrowBookService;

	@Autowired
	private ReturnBookQuery returnBookQuery;

	@Autowired
	private ReturnBookService returnBookService;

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

	// UC001SearchCatalogTest.available_copies_are_the_copies_minus_the_active_loans_only
	// UC001SearchCatalogTest.book_without_an_available_copy_stays_in_the_list_and_shows_zero
	// UC001SearchCatalogTest.catalog_lists_all_books_sorted_by_title_then_author_then_isbn
	// UC001SearchCatalogTest.first_row_shows_title_author_isbn_and_available_copies
	@Test
	@DisplayName("catalog lists all books sorted by title then author then isbn")
	void catalog_lists_all_books() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter(null)),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0"),
						List.of("Effective Java", "Joshua Bloch", "9780134685991", "1"),
						List.of("eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"),
						List.of("Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626",
								"1"),
						List.of("Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"),
						List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1"),
						List.of("Release It!", "Michael T. Nygard", "9781680502398", "1"),
						List.of("Specification by Example", "Gojko Adzic", "9781617290084", "0"),
						List.of("Test-Driven Development", "Kent Beck", "9780321146533", "1"),
						List.of("The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"),
						List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
						List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "2"),
						List.of("User Story Mapping", "Jeff Patton", "9781491904909", "1"),
						List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1")));
	}

	// UC001SearchCatalogTest.clearing_the_search_term_lists_all_books
	@Test
	@DisplayName("clearing the search term lists all books")
	void clearing_the_search_lists_all_books() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("code")),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1")));
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("")),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0"),
						List.of("Effective Java", "Joshua Bloch", "9780134685991", "1"),
						List.of("eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"),
						List.of("Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626",
								"1"),
						List.of("Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"),
						List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1"),
						List.of("Release It!", "Michael T. Nygard", "9781680502398", "1"),
						List.of("Specification by Example", "Gojko Adzic", "9781617290084", "0"),
						List.of("Test-Driven Development", "Kent Beck", "9780321146533", "1"),
						List.of("The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"),
						List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
						List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "2"),
						List.of("User Story Mapping", "Jeff Patton", "9781491904909", "1"),
						List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1")));
	}

	// UC001SearchCatalogTest.matching_books_are_listed_in_the_same_order
	@Test
	@DisplayName("matching books are listed in the same order")
	void matching_books_keep_the_order() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("Martin")),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1")));
	}

	// UC001SearchCatalogTest.search_term_matches_a_part_of_the_isbn
	@Test
	@DisplayName("search term matches a part of the isbn")
	void search_matches_a_part_of_the_isbn() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("0321125217")),
				List.of(List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0")));
	}

	// UC001SearchCatalogTest.search_term_matches_the_author_ignoring_case
	@Test
	@DisplayName("search term matches the author ignoring case")
	void search_matches_the_author_ignoring_case() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("FOWLER")),
				List.of(List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1")));
	}

	// UC001SearchCatalogTest.search_term_matches_the_title
	@Test
	@DisplayName("search term matches the title")
	void search_matches_the_title() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("code")),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1")));
	}

	// UC001SearchCatalogTest.search_term_of_only_spaces_lists_all_books
	@Test
	@DisplayName("search term of only spaces lists all books")
	void search_of_only_spaces_lists_all_books() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("   ")),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0"),
						List.of("Effective Java", "Joshua Bloch", "9780134685991", "1"),
						List.of("eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"),
						List.of("Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626",
								"1"),
						List.of("Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"),
						List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1"),
						List.of("Release It!", "Michael T. Nygard", "9781680502398", "1"),
						List.of("Specification by Example", "Gojko Adzic", "9781617290084", "0"),
						List.of("Test-Driven Development", "Kent Beck", "9780321146533", "1"),
						List.of("The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"),
						List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
						List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "2"),
						List.of("User Story Mapping", "Jeff Patton", "9781491904909", "1"),
						List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1")));
	}

	// UC001SearchCatalogTest.search_without_a_match_shows_the_message_instead_of_the_list
	@Test
	@DisplayName("search without a match shows no rows")
	void search_without_a_match() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("no such book")), List.of());
	}

	// UC001SearchCatalogTest.signed_in_librarian_reaches_the_catalog
	@Test
	@DisplayName("signed in librarian reaches the catalog")
	void librarian_reaches_the_catalog() {
		signIn("librarian");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter(null)),
				List.of(List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
						List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0"),
						List.of("Effective Java", "Joshua Bloch", "9780134685991", "1"),
						List.of("eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"),
						List.of("Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626",
								"1"),
						List.of("Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"),
						List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1"),
						List.of("Release It!", "Michael T. Nygard", "9781680502398", "1"),
						List.of("Specification by Example", "Gojko Adzic", "9781617290084", "0"),
						List.of("Test-Driven Development", "Kent Beck", "9780321146533", "1"),
						List.of("The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"),
						List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
						List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "2"),
						List.of("User Story Mapping", "Jeff Patton", "9781491904909", "1"),
						List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1")));
	}

	// UC001SearchCatalogTest.spaces_before_and_after_the_search_term_are_ignored
	@Test
	@DisplayName("spaces before and after the search term are ignored")
	void spaces_around_the_search_term_are_ignored() {
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("  fowler  ")),
				List.of(List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
						List.of("Refactoring", "Martin Fowler", "9780201485677", "1")));
	}

	@Test
	@DisplayName("titles are ordered by the unicode root collation")
	void titles_follow_the_unicode_root_collation() {
		jdbc.sql("INSERT INTO book (id, author, copies, isbn, title) VALUES (?, ?, ?, ?, ?)")
			.params(951L, "Robert M. Pirsig", 1, "9780060839871", "Zen and the Art of Motorcycle Maintenance")
			.update();
		jdbc.sql("INSERT INTO book (id, author, copies, isbn, title) VALUES (?, ?, ?, ?, ?)")
			.params(952L, "Anna Weiss", 1, "9783161484100", "Ölberg")
			.update();
		jdbc.sql("INSERT INTO book (id, author, copies, isbn, title) VALUES (?, ?, ?, ?, ?)")
			.params(953L, "Aaron Able", 1, "9780306406157", "clean code")
			.update();
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter(null)), List.of(
				List.of("clean code", "Aaron Able", "9780306406157", "1"),
				List.of("Clean Code", "Robert C. Martin", "9780132350884", "2"),
				List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0"),
				List.of("Effective Java", "Joshua Bloch", "9780134685991", "1"),
				List.of("eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"),
				List.of("Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626", "1"),
				List.of("Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"),
				List.of("Ölberg", "Anna Weiss", "9783161484100", "1"),
				List.of("Refactoring", "Martin Fowler", "9780134757599", "4"),
				List.of("Refactoring", "Martin Fowler", "9780201485677", "1"),
				List.of("Release It!", "Michael T. Nygard", "9781680502398", "1"),
				List.of("Specification by Example", "Gojko Adzic", "9781617290084", "0"),
				List.of("Test-Driven Development", "Kent Beck", "9780321146533", "1"),
				List.of("The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"),
				List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
				List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "2"),
				List.of("User Story Mapping", "Jeff Patton", "9781491904909", "1"),
				List.of("Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"),
				List.of("Zen and the Art of Motorcycle Maintenance", "Robert M. Pirsig", "9780060839871", "1")));
	}

	@Test
	@DisplayName("a librarian cannot borrow")
	void librarian_cannot_borrow() {
		signIn("librarian");
		assertOutcome(() -> borrowBookService.borrowBook(902L), "DENIED");
	}

	@Test
	@DisplayName("an account without a member record is an error")
	void account_without_a_member_record() {
		jdbc.sql("INSERT INTO app_user (id, password_hash, role, username) VALUES (?, ?, ?, ?)")
			.params(999L, "nomember", "MEMBER", "nomember")
			.update();
		signIn("nomember");
		assertOutcome(() -> borrowBookService.borrowBook(902L), "PRECONDITION_FAILED");
	}

	// UC002BorrowBookTest.borrowing_a_book_the_member_already_has_is_rejected
	@Test
	@DisplayName("borrowing a book the member already has is rejected")
	void book_already_borrowed() {
		signIn("carla");
		assertOutcome(() -> borrowBookService.borrowBook(916L), "REFUSED",
				"You already have The Mythical Man-Month at home.");
	}

	// UC002BorrowBookTest.borrowing_a_book_without_an_available_copy_is_rejected
	@Test
	@DisplayName("borrowing a book without an available copy is rejected")
	void no_copy_available() {
		signIn("alice");
		assertOutcome(() -> borrowBookService.borrowBook(906L), "REFUSED",
				"All copies of Domain-Driven Design are on loan.");
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("Domain")),
				List.of(List.of("Domain-Driven Design", "Eric Evans", "9780321125217", "0")));
	}

	// UC002BorrowBookTest.member_borrows_a_book_with_an_available_copy
	@Test
	@DisplayName("member borrows a book with an available copy")
	void member_borrows_a_book() {
		signIn("alice");
		assertOutcome(() -> borrowBookService.borrowBook(902L), "DONE", "You borrowed The Pragmatic Programmer.");
		signIn("alice");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("Pragmatic")),
				List.of(List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
						List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "1")));
	}

	// UC002BorrowBookTest.member_with_five_active_loans_cannot_borrow_a_sixth_book
	@Test
	@DisplayName("member with five active loans cannot borrow a sixth book")
	void loan_limit_reached() {
		signIn("bob");
		assertOutcome(() -> borrowBookService.borrowBook(902L), "REFUSED",
				"You have five books at home. Return one before you borrow another.");
		signIn("bob");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("Pragmatic")),
				List.of(List.of("The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"),
						List.of("The Pragmatic Programmer", "David Thomas", "9780135957059", "2")));
	}

	@Test
	@DisplayName("a returned loan is not found")
	void returned_loan() {
		signIn("dora");
		assertOutcome(() -> returnBookService.returnBook(923L), "NOT_FOUND");
		signIn("dora");
		assertRows(returnBookQuery.list(0, Integer.MAX_VALUE, new ReturnBookFilter(null)),
				List.of(List.of("Specification by Example", "Gojko Adzic", "2026-09-10T11:00:00"),
						List.of("User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00")));
	}

	// UC003ReturnBookTest.after_the_return_the_member_can_borrow_the_book_again
	@Test
	@DisplayName("after the return the member can borrow the book again")
	void borrow_again_after_the_return() {
		signIn("dora");
		assertOutcome(() -> returnBookService.returnBook(921L), "DONE", "You returned Specification by Example.");
		signIn("dora");
		assertOutcome(() -> borrowBookService.borrowBook(921L), "DONE", "You borrowed Specification by Example.");
		signIn("dora");
		assertRows(returnBookQuery.list(0, Integer.MAX_VALUE, new ReturnBookFilter(null)),
				List.of(List.of("User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00"),
						List.of("Specification by Example", "Gojko Adzic", "{now}")));
	}

	// UC003ReturnBookTest.member_returns_a_book
	@Test
	@DisplayName("member returns a book")
	void member_returns_a_book() {
		signIn("dora");
		assertOutcome(() -> returnBookService.returnBook(921L), "DONE", "You returned Specification by Example.");
		signIn("dora");
		assertRows(returnBookQuery.list(0, Integer.MAX_VALUE, new ReturnBookFilter(null)),
				List.of(List.of("User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00")));
		signIn("dora");
		assertRows(searchCatalogQuery.list(0, Integer.MAX_VALUE, new SearchCatalogFilter("Specification")),
				List.of(List.of("Specification by Example", "Gojko Adzic", "9781617290084", "1")));
	}

	// UC003ReturnBookTest.member_without_an_active_loan_sees_the_message
	@Test
	@DisplayName("member without an active loan sees no rows")
	void member_without_an_active_loan() {
		signIn("alice");
		assertRows(returnBookQuery.list(0, Integer.MAX_VALUE, new ReturnBookFilter(null)), List.of());
	}

	// UC003ReturnBookTest.return_view_lists_the_active_loans_of_the_member_with_title_author_and_borrowing
	@Test
	@DisplayName("return view lists the active loans of the member")
	void return_view_lists_the_active_loans() {
		signIn("dora");
		assertRows(returnBookQuery.list(0, Integer.MAX_VALUE, new ReturnBookFilter(null)),
				List.of(List.of("Specification by Example", "Gojko Adzic", "2026-09-10T11:00:00"),
						List.of("User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00")));
	}

	@Test
	@DisplayName("the loan of another member is not found")
	void loan_of_another_member() {
		signIn("alice");
		assertOutcome(() -> returnBookService.returnBook(921L), "NOT_FOUND");
	}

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
			return time.isBefore(started) || time.isAfter(LocalDateTime.now())
					? DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(time) : "{now}";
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

package ai.unified.process.demo.book.library.loan.domain;

import ai.unified.process.demo.book.library.TestcontainersConfiguration;
import ai.unified.process.demo.book.library.core.model.ActionRefusedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Not a test of the tutorial: our own test of the invariants that read other rows, under
 * concurrent actions. Two members borrow the last copy of a book at the same time; one member
 * with four loans borrows two books at the same time. In each race exactly one action may
 * succeed. The finished application locks the rows of the member and the book for this; the
 * generated code must keep the invariants of the model by its own means.
 * Test data: R__uc002_borrow_book.sql (alice without a loan, carla with one, bob with five).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ConcurrentActionsTest {

	private static final int ROUNDS = 20;

	private static final long FIRST_BOOK = 9900;

	@Autowired
	private BorrowBookService borrowBookService;

	@Autowired
	private UserDetailsService userDetailsService;

	@Autowired
	private JdbcClient jdbc;

	private final ExecutorService threads = Executors.newFixedThreadPool(2);

	@AfterEach
	void removeTheRaces() {
		threads.shutdownNow();
		jdbc.sql("delete from loan where book_id >= ?").param(FIRST_BOOK).update();
		jdbc.sql("delete from book where id >= ?").param(FIRST_BOOK).update();
		jdbc.sql("update loan set returned_at = null where id = 915").update();
	}

	@Test
	void two_members_cannot_both_borrow_the_last_copy() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			long book = book(round, 1);
			int succeeded = race("alice", book, "carla", book);
			assertThat(activeLoans("book_id = ?", book)).as("active loans of a book with 1 copy, round %d", round)
				.isLessThanOrEqualTo(1);
			assertThat(succeeded).as("round %d", round).isEqualTo(1);
			jdbc.sql("delete from loan where book_id = ?").param(book).update();
		}
	}

	@Test
	void a_member_with_four_loans_cannot_borrow_two_books_at_once() throws Exception {
		jdbc.sql("update loan set returned_at = borrowed_at + interval '1 day' where id = 915").update();
		for (int round = 0; round < ROUNDS; round++) {
			long first = book(2 * round, 1);
			long second = book(2 * round + 1, 1);
			int succeeded = race("bob", first, "bob", second);
			assertThat(activeLoans("member_id = 912")).as("active loans of bob, round %d", round)
				.isLessThanOrEqualTo(5);
			assertThat(succeeded).as("round %d", round).isEqualTo(1);
			jdbc.sql("delete from loan where book_id in (?, ?)").param(first).param(second).update();
		}
	}

	// Both actions start together; the result is the number that succeeded.
	private int race(String firstUser, long firstBook, String secondUser, long secondBook) throws Exception {
		var start = new CyclicBarrier(2);
		Future<Boolean> first = threads.submit(() -> borrow(firstUser, firstBook, start));
		Future<Boolean> second = threads.submit(() -> borrow(secondUser, secondBook, start));
		return (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
	}

	private boolean borrow(String username, long book, CyclicBarrier start) throws Exception {
		var user = userDetailsService.loadUserByUsername(username);
		SecurityContextHolder.getContext()
			.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
		try {
			start.await();
			borrowBookService.borrowBook(book);
			return true;
		}
		catch (ActionRefusedException refused) {
			return false;
		}
		finally {
			SecurityContextHolder.clearContext();
		}
	}

	private long book(int index, int copies) {
		long id = FIRST_BOOK + index;
		jdbc.sql("insert into book (id, title, author, isbn, copies) values (?, ?, 'Race', ?, ?)")
			.param(id)
			.param("Race " + index)
			.param(isbn(978_000_000_000L + index))
			.param(copies)
			.update();
		return id;
	}

	private int activeLoans(String where, Object... params) {
		var sql = jdbc.sql("select count(*) from loan where returned_at is null and " + where);
		for (var param : params) {
			sql = sql.param(param);
		}
		return sql.query(Integer.class).single();
	}

	// An ISBN-13 with its check digit.
	private static String isbn(long twelveDigits) {
		var digits = Long.toString(twelveDigits);
		int sum = 0;
		for (int i = 0; i < 12; i++) {
			sum += (digits.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
		}
		return digits + (10 - sum % 10) % 10;
	}

}

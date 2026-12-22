package ai.unified.process.demo.book.library.loan.domain;

import ai.unified.process.demo.book.library.core.model.Invariants;
import ai.unified.process.demo.book.library.core.model.NotFoundException;
import ai.unified.process.demo.book.library.core.model.PreconditionFailedException;
import ai.unified.process.demo.book.library.core.model.Transactions;
import ai.unified.process.demo.book.library.core.security.CurrentUser;
import org.jooq.DSLContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
// The action "Borrow" (app:Action): role; target; preconditions; effect; invariants, all or
// nothing, in one serializable transaction (Transactions); confirmation.
@Service
public class BorrowBookService {

	private final DSLContext ctx;

	private final CurrentUser currentUser;

	private final Invariants invariants;

	private final Transactions transactions;

	public BorrowBookService(DSLContext ctx, CurrentUser currentUser, Invariants invariants,
			Transactions transactions) {
		this.ctx = ctx;
		this.currentUser = currentUser;
		this.invariants = invariants;
		this.transactions = transactions;
	}

	public String borrowBook(long target) {
		var user = currentUser.require();
		String role = user.role().name();
		if (!List.of("MEMBER").contains(role)) {
			throw new AccessDeniedException("The role " + role + " may not do Borrow");
		}
		long account = user.appUserId();
		LocalDateTime now = LocalDateTime.now();
		return transactions.serializable(() -> {
			// The target: readable by the account, in the state of the action; else it
			// does not exist for it.
			if (!exists("SELECT EXISTS (SELECT 1 FROM book this_0 WHERE this_0.id = ? AND ((? = 'MEMBER')))", target,
					role)) {
				throw new NotFoundException("Book " + target + " not found");
			}
			// Precondition: ASK { ?member lib:account $account }
			if (!exists(
					"SELECT EXISTS (SELECT 1 FROM book book_1, member member_2 WHERE book_1.id = ? AND member_2.user_id = ?)",
					target, account)) {
				throw new PreconditionFailedException("Borrow: a precondition is false");
			}
			// The effect
			ctx.execute(
					"INSERT INTO loan (book_id, member_id, borrowed_at) SELECT book_1.id, member_2.id, ? FROM book book_1, member member_2 WHERE book_1.id = ? AND member_2.user_id = ?",
					now, target, account);
			invariants.check();
			var values = ctx.fetchSingle("SELECT book_1.title AS title FROM book book_1 WHERE book_1.id = ?", target);
			return "You borrowed {?title}.".replace("{?title}", String.valueOf(values.get("title")));
		});
	}

	private boolean exists(String sql, Object... bindings) {
		return Boolean.TRUE.equals(ctx.fetchValue(sql, bindings));
	}

}

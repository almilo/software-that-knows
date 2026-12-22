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
// The action "Return" (app:Action): role; target; preconditions; effect; invariants, all or
// nothing, in one serializable transaction (Transactions); confirmation.
@Service
public class ReturnBookService {

	private final DSLContext ctx;

	private final CurrentUser currentUser;

	private final Invariants invariants;

	private final Transactions transactions;

	public ReturnBookService(DSLContext ctx, CurrentUser currentUser, Invariants invariants,
			Transactions transactions) {
		this.ctx = ctx;
		this.currentUser = currentUser;
		this.invariants = invariants;
		this.transactions = transactions;
	}

	public String returnBook(long target) {
		var user = currentUser.require();
		String role = user.role().name();
		if (!List.of("MEMBER").contains(role)) {
			throw new AccessDeniedException("The role " + role + " may not do Return");
		}
		long account = user.appUserId();
		LocalDateTime now = LocalDateTime.now();
		return transactions.serializable(() -> {
			// The target: readable by the account, in the state of the action; else it
			// does not exist for it.
			if (!exists(
					"SELECT EXISTS (SELECT 1 FROM loan this_0 WHERE this_0.id = ? AND ((? = 'MEMBER' AND EXISTS (SELECT 1 FROM member member_1 WHERE member_1.id = this_0.member_id AND member_1.user_id = ?))) AND this_0.returned_at IS NULL)",
					target, role, account)) {
				throw new NotFoundException("Loan " + target + " not found");
			}
			// The effect
			ctx.execute("UPDATE loan AS loan_2 SET returned_at = ? WHERE loan_2.id = ?", now, target);
			invariants.check();
			var values = ctx.fetchSingle(
					"SELECT book_3.title AS title FROM loan loan_4, book book_3 WHERE loan_4.id = ? AND book_3.id = loan_4.book_id",
					target);
			return "You returned {?title}.".replace("{?title}", String.valueOf(values.get("title")));
		});
	}

	private boolean exists(String sql, Object... bindings) {
		return Boolean.TRUE.equals(ctx.fetchValue(sql, bindings));
	}

}

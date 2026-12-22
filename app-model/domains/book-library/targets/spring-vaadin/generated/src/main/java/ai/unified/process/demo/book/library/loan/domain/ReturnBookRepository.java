package ai.unified.process.demo.book.library.loan.domain;

import ai.unified.process.demo.book.library.core.security.CurrentUser;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Records;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

import static ai.unified.process.demo.book.library.db.Tables.LOAN;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@Repository
public class ReturnBookRepository {

	private final DSLContext ctx;

	private final CurrentUser currentUser;

	public ReturnBookRepository(DSLContext ctx, CurrentUser currentUser) {
		this.ctx = ctx;
		this.currentUser = currentUser;
	}

	public List<ActiveLoan> findAll(int offset, int limit) {
		return ctx
			.select(LOAN.ID,
					DSL.field("(SELECT book_1.title FROM book book_1 WHERE book_1.id = loan.book_id)", String.class),
					DSL.field("(SELECT book_1.author FROM book book_1 WHERE book_1.id = loan.book_id)", String.class),
					LOAN.BORROWED_AT)
			.from(LOAN)
			.where(conditions())
			.orderBy(LOAN.BORROWED_AT, LOAN.ID)
			.offset(offset)
			.limit(limit)
			.fetch(Records.mapping(ActiveLoan::new));
	}

	public int count() {
		return ctx.fetchCount(LOAN, conditions());
	}

	private Condition conditions() {
		return DSL.noCondition().and(access()).and("loan.returned_at IS NULL");
	}

	// Access to rows (app:readableBy): for the role of the account, the rows it may read.
	private Condition access() {
		var user = currentUser.require();
		String role = user.role().name();
		long account = user.appUserId();
		return DSL.condition(
				"((? = 'MEMBER' AND EXISTS (SELECT 1 FROM member member_1 WHERE member_1.id = loan.member_id AND member_1.user_id = ?)))",
				role, account);
	}

}

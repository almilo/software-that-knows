package ai.unified.process.demo.book.library.core.model;

import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
// The invariants that read more than one row (the others are CHECK constraints of the
// tables). An action checks them after its effect, in its transaction: a violation refuses
// the action, and the transaction changes nothing.
@Component
public class Invariants {

	private final DSLContext ctx;

	public Invariants(DSLContext ctx) {
		this.ctx = ctx;
	}

	public void check() {
		check("SELECT book_1.id AS focus, book_1.title AS title FROM book book_1 WHERE (((book_1.copies - (SELECT count(*) FROM loan loan_2 WHERE loan_2.book_id = book_1.id AND loan_2.returned_at IS NULL))) < 0)",
				"All copies of {?title} are on loan.");
		check("SELECT member_3.id AS focus FROM member member_3, app_user app_user_4 WHERE app_user_4.id = member_3.user_id AND (app_user_4.role <> 'MEMBER')",
				"Only a user account with the role Member can have a member record.");
		check("SELECT loan_5.id AS focus, book_6.title AS title FROM loan loan_5, book book_6, member member_7, loan loan_8 WHERE loan_5.returned_at IS NULL AND book_6.id = loan_5.book_id AND member_7.id = loan_5.member_id AND loan_8.book_id = book_6.id AND loan_8.returned_at IS NULL AND loan_8.member_id = member_7.id AND (loan_8.id <> loan_5.id)",
				"You already have {?title} at home.");
		check("SELECT member_9.id AS focus FROM member member_9, loan loan_10 WHERE loan_10.member_id = member_9.id AND loan_10.returned_at IS NULL GROUP BY member_9.id HAVING (count(*) > 5)",
				"You have five books at home. Return one before you borrow another.");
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

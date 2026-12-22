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
		check("SELECT book_1.title AS title FROM book book_1 WHERE (((book_1.copies - (SELECT count(*) FROM loan loan_2 WHERE loan_2.book_id = book_1.id AND loan_2.returned_at IS NULL))) < 0)",
				"All copies of {?title} are on loan.");
		check("SELECT 1 FROM member member_1, app_user app_user_2 WHERE app_user_2.id = member_1.user_id AND (app_user_2.role <> 'MEMBER')",
				"Only a user account with the role Member can have a member record.");
		check("SELECT book_2.title AS title FROM loan loan_1, book book_2, member member_3, loan loan_4 WHERE loan_1.returned_at IS NULL AND book_2.id = loan_1.book_id AND member_3.id = loan_1.member_id AND loan_4.book_id = book_2.id AND loan_4.returned_at IS NULL AND loan_4.member_id = member_3.id AND (loan_4.id <> loan_1.id)",
				"You already have {?title} at home.");
		check("SELECT 1 FROM member member_1, loan loan_2 WHERE loan_2.member_id = member_1.id AND loan_2.returned_at IS NULL GROUP BY member_1.id HAVING (count(*) > 5)",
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

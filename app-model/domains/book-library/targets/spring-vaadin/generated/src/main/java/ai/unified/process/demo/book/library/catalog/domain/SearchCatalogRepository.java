package ai.unified.process.demo.book.library.catalog.domain;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Records;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.util.List;

import static ai.unified.process.demo.book.library.db.Tables.BOOK_DERIVED;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@Repository
public class SearchCatalogRepository {

	private final DSLContext ctx;

	public SearchCatalogRepository(DSLContext ctx) {
		this.ctx = ctx;
	}

	public List<BookListItem> findAll(int offset, int limit, String searchTerm) {
		return ctx
			.select(BOOK_DERIVED.ID, BOOK_DERIVED.TITLE, BOOK_DERIVED.AUTHOR, BOOK_DERIVED.ISBN,
					BOOK_DERIVED.AVAILABLE_COPIES)
			.from(BOOK_DERIVED)
			.where(conditions(searchTerm))
			.orderBy(BOOK_DERIVED.TITLE.collate("app_ordering_ignore_case"),
					BOOK_DERIVED.AUTHOR.collate("app_ordering_ignore_case"), BOOK_DERIVED.ISBN.collate("app_ordering"),
					BOOK_DERIVED.ID)
			.offset(offset)
			.limit(limit)
			.fetch(Records.mapping(BookListItem::new));
	}

	public int count(String searchTerm) {
		return ctx.fetchCount(BOOK_DERIVED, conditions(searchTerm));
	}

	private Condition conditions(String searchTerm) {
		return DSL.noCondition().and(search(searchTerm.strip()));
	}

	// The search; an empty text keeps every row.
	private static Condition search(String searchTerm) {
		if (searchTerm.isEmpty()) {
			return DSL.noCondition();
		}
		return DSL.or(BOOK_DERIVED.TITLE.containsIgnoreCase(searchTerm),
				BOOK_DERIVED.AUTHOR.containsIgnoreCase(searchTerm), BOOK_DERIVED.ISBN.containsIgnoreCase(searchTerm));
	}

}

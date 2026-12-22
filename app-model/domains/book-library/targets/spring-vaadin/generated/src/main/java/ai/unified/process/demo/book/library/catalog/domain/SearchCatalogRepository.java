package ai.unified.process.demo.book.library.catalog.domain;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Records;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

import static ai.unified.process.demo.book.library.db.Tables.BOOK_DERIVED;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@Repository
public class SearchCatalogRepository {

	private final DSLContext ctx;

	public SearchCatalogRepository(DSLContext ctx) {
		this.ctx = ctx;
	}

	public List<BookListItem> findAll(SearchCatalogFilter filter, int offset, int limit) {
		return ctx
			.select(BOOK_DERIVED.ID, BOOK_DERIVED.TITLE, BOOK_DERIVED.AUTHOR, BOOK_DERIVED.ISBN,
					BOOK_DERIVED.AVAILABLE_COPIES)
			.from(BOOK_DERIVED)
			.where(conditions(filter))
			.orderBy(BOOK_DERIVED.TITLE.collate("app_ordering_ignore_case"),
					BOOK_DERIVED.AUTHOR.collate("app_ordering_ignore_case"), BOOK_DERIVED.ISBN.collate("app_ordering"))
			.offset(offset)
			.limit(limit)
			.fetch(Records.mapping(BookListItem::new));
	}

	public int count(SearchCatalogFilter filter) {
		return ctx.fetchCount(BOOK_DERIVED, conditions(filter));
	}

	private Condition conditions(SearchCatalogFilter filter) {
		return access().and(DSL.noCondition()).and(search(filter));
	}

	// Access to rows (app:readableBy): every role of the view reads every row.
	private Condition access() {
		return DSL.noCondition();
	}

	// The search: spaces at the start and the end are ignored; an empty text keeps every
	// row.
	private static Condition search(SearchCatalogFilter filter) {
		String searchTerm = filter.searchTerm() == null ? "" : filter.searchTerm().strip();
		if (searchTerm.isEmpty()) {
			return DSL.noCondition();
		}
		return BOOK_DERIVED.TITLE.containsIgnoreCase(searchTerm)
			.or(BOOK_DERIVED.AUTHOR.containsIgnoreCase(searchTerm)
				.or(BOOK_DERIVED.ISBN.containsIgnoreCase(searchTerm)));
	}

}

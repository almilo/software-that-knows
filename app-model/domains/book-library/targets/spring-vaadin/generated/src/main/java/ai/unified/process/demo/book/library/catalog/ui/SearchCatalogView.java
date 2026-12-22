package ai.unified.process.demo.book.library.catalog.ui;

import ai.unified.process.demo.book.library.catalog.domain.SearchCatalogFilter;
import ai.unified.process.demo.book.library.catalog.domain.BookListItem;
import ai.unified.process.demo.book.library.catalog.domain.SearchCatalogQuery;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import ai.unified.process.demo.book.library.loan.domain.BorrowBookService;
import ai.unified.process.demo.book.library.core.model.ActionRefusedException;
import ai.unified.process.demo.book.library.core.ui.components.Notifier;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.spring.security.AuthenticationContext;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@RolesAllowed({ "LIBRARIAN", "MEMBER" })
@Route("catalog")
@PageTitle("Catalog")
@Menu(title = "Catalog", order = 1)
public class SearchCatalogView extends VerticalLayout {

	static final String EMPTY_TEXT = "The catalog contains no books yet.";

	static final String NO_MATCH_TEXT = "No books match your search.";

	private final transient SearchCatalogQuery query;

	private final Grid<BookListItem> grid = new Grid<>(BookListItem.class, false);

	private final TextField search = new TextField("Search");

	private final transient BorrowBookService borrowBookService;

	public SearchCatalogView(SearchCatalogQuery query, BorrowBookService borrowBookService,
			AuthenticationContext authenticationContext) {
		this.query = query;
		this.borrowBookService = borrowBookService;
		setSizeFull();

		grid.setId("catalog-grid");
		grid.addColumn(BookListItem::title).setHeader("Title").setKey("title");
		grid.addColumn(BookListItem::author).setHeader("Author").setKey("author");
		grid.addColumn(BookListItem::isbn).setHeader("ISBN").setKey("isbn");
		grid.addColumn(BookListItem::availableCopies)
			.setHeader("Available Copies")
			.setKey("availableCopies")
			.setTextAlign(ColumnTextAlign.END);
		grid.setItems(q -> this.query.list(q.getOffset(), q.getLimit(), filter()).stream(),
				_ -> this.query.count(filter()));
		grid.setSizeFull();

		var toolbar = new HorizontalLayout();
		toolbar.setAlignItems(Alignment.BASELINE);
		search.setId("catalog-search");
		search.setClearButtonVisible(true);
		search.setValueChangeMode(ValueChangeMode.LAZY);
		search.addValueChangeListener(_ -> refresh());
		toolbar.add(search);
		var borrowBookButton = new Button("Borrow",
				_ -> grid.asSingleSelect().getOptionalValue().ifPresent(this::borrowBook));
		borrowBookButton.setEnabled(false);
		grid.asSingleSelect().addValueChangeListener(event -> borrowBookButton.setEnabled(event.getValue() != null));
		borrowBookButton.setVisible(authenticationContext.hasAnyRole("MEMBER"));
		toolbar.add(borrowBookButton);
		add(toolbar, grid);
		setFlexGrow(1, grid);
		updateEmptyStateText();
	}

	// The action of the row: its confirmation, or the message of the invariant it would
	// break.
	private void borrowBook(BookListItem row) {
		try {
			Notifier.success(borrowBookService.borrowBook(row.id()));
			refresh();
		}
		catch (ActionRefusedException e) {
			Notifier.error(e.getMessage());
		}
	}

	private SearchCatalogFilter filter() {
		return new SearchCatalogFilter(search.getValue());
	}

	private void refresh() {
		updateEmptyStateText();
		grid.getDataProvider().refreshAll();
	}

	// app:emptyText when the account can see no row at all; app:noMatchText when it can
	// see
	// rows, but none agrees with the search text.
	private void updateEmptyStateText() {
		boolean noRow = search.getValue().isBlank() || query.count(new SearchCatalogFilter(null)) == 0;
		grid.setEmptyStateText(noRow ? EMPTY_TEXT : NO_MATCH_TEXT);
	}

}

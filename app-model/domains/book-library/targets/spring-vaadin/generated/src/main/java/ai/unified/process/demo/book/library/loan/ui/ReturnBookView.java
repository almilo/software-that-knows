package ai.unified.process.demo.book.library.loan.ui;

import ai.unified.process.demo.book.library.loan.domain.ReturnBookFilter;
import ai.unified.process.demo.book.library.loan.domain.ActiveLoan;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookQuery;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookService;
import ai.unified.process.demo.book.library.core.model.ActionRefusedException;
import ai.unified.process.demo.book.library.core.ui.components.Notifier;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.spring.security.AuthenticationContext;
import org.jspecify.annotations.Nullable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@RolesAllowed({ "MEMBER" })
@Route("return-book")
@PageTitle("Return book")
@Menu(title = "Return book", order = 3)
public class ReturnBookView extends VerticalLayout {

	static final String EMPTY_TEXT = "You have no books at home.";

	static final String NO_MATCH_TEXT = "You have no books at home.";

	private final transient ReturnBookQuery query;

	private final Grid<ActiveLoan> grid = new Grid<>(ActiveLoan.class, false);

	private final transient ReturnBookService returnBookService;

	// app:dateTimePattern
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	public ReturnBookView(ReturnBookQuery query, ReturnBookService returnBookService,
			AuthenticationContext authenticationContext) {
		this.query = query;
		this.returnBookService = returnBookService;
		setSizeFull();

		grid.setId("loan-grid");
		grid.addColumn(ActiveLoan::title).setHeader("Title").setKey("title");
		grid.addColumn(ActiveLoan::author).setHeader("Author").setKey("author");
		grid.addColumn(row -> format(row.borrowedAt())).setHeader("Borrowed").setKey("borrowedAt");
		grid.setItems(q -> this.query.list(q.getOffset(), q.getLimit(), filter()).stream(),
				_ -> this.query.count(filter()));
		grid.setSizeFull();

		var toolbar = new HorizontalLayout();
		toolbar.setAlignItems(Alignment.BASELINE);
		var returnBookButton = new Button("Return",
				_ -> grid.asSingleSelect().getOptionalValue().ifPresent(this::returnBook));
		returnBookButton.setEnabled(false);
		grid.asSingleSelect().addValueChangeListener(event -> returnBookButton.setEnabled(event.getValue() != null));
		returnBookButton.setVisible(authenticationContext.hasAnyRole("MEMBER"));
		toolbar.add(returnBookButton);
		add(toolbar, grid);
		setFlexGrow(1, grid);
		updateEmptyStateText();
	}

	// The action of the row: its confirmation, or the message of the invariant it would
	// break.
	private void returnBook(ActiveLoan row) {
		try {
			Notifier.success(returnBookService.returnBook(row.id()));
			refresh();
		}
		catch (ActionRefusedException e) {
			Notifier.error(e.getMessage());
		}
	}

	private static String format(@Nullable LocalDateTime value) {
		return value == null ? "" : DATE_TIME.format(value);
	}

	private ReturnBookFilter filter() {
		return new ReturnBookFilter(null);
	}

	private void refresh() {
		updateEmptyStateText();
		grid.getDataProvider().refreshAll();
	}

	// app:emptyText when the account can see no row at all; app:noMatchText when it can
	// see
	// rows, but none agrees with the search text.
	private void updateEmptyStateText() {
		grid.setEmptyStateText(EMPTY_TEXT);
	}

}

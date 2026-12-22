package ai.unified.process.demo.book.library.loan.ui;

import ai.unified.process.demo.book.library.core.model.ActionRefusedException;
import ai.unified.process.demo.book.library.core.ui.components.Notifier;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookService;
import ai.unified.process.demo.book.library.loan.domain.ActiveLoan;
import ai.unified.process.demo.book.library.loan.domain.ReturnBookQuery;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@RolesAllowed({ "MEMBER" })
@Route("return-book")
@PageTitle("Return book")
@Menu(title = "Return book", order = 3)
public class ReturnBookView extends VerticalLayout {

	static final String EMPTY_TEXT = "You have no books at home.";

	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private final transient ReturnBookQuery query;

	private final transient ReturnBookService returnBookService;

	private final Grid<ActiveLoan> grid = new Grid<>(ActiveLoan.class, false);

	public ReturnBookView(ReturnBookQuery query, ReturnBookService returnBookService,
			AuthenticationContext authenticationContext) {
		this.query = query;
		this.returnBookService = returnBookService;
		setSizeFull();

		grid.setId("loan-grid");
		grid.addColumn(ActiveLoan::title).setHeader("Title").setKey("title");
		grid.addColumn(ActiveLoan::author).setHeader("Author").setKey("author");
		grid.addColumn(row -> format(row.borrowedAt())).setHeader("Borrowed").setKey("borrowedAt");
		grid.setItems(q -> this.query.list(q.getOffset(), q.getLimit()).stream(), _ -> this.query.count());
		grid.setSizeFull();

		var toolbar = new HorizontalLayout();
		toolbar.setAlignItems(Alignment.BASELINE);
		var returnBookButton = new Button("Return",
				_ -> grid.asSingleSelect().getOptionalValue().ifPresent(this::returnBook));
		returnBookButton.setEnabled(false);
		grid.asSingleSelect().addValueChangeListener(event -> returnBookButton.setEnabled(event.getValue() != null));
		returnBookButton.setVisible(authenticationContext.hasAnyRole("MEMBER"));
		toolbar.add(returnBookButton);
		add(toolbar);
		add(grid);
		setFlexGrow(1, grid);
		grid.setEmptyStateText(EMPTY_TEXT);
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

	private void refresh() {
		grid.getDataProvider().refreshAll();
	}

}

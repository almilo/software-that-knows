package ai.unifiedprocess.petclinic.owner.ui;

import ai.unifiedprocess.petclinic.core.ui.PageParts;
import ai.unifiedprocess.petclinic.owner.domain.OwnerListing;
import ai.unifiedprocess.petclinic.owner.domain.OwnerRepository;
import ai.unifiedprocess.petclinic.core.ui.MainLayout;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Route(value = "owners/find", layout = MainLayout.class)
@PageTitle("Find Owners")
public class FindOwnersByLastNameView extends VerticalLayout {

	private final transient OwnerRepository ownerRepository;

	private final TextField search = new TextField("Last name");

	private final Grid<OwnerListing> grid = new Grid<>(OwnerListing.class, false);

	public FindOwnersByLastNameView(OwnerRepository ownerRepository) {
		this.ownerRepository = ownerRepository;
		setSizeFull();

		search.setClearButtonVisible(true);
		var button = new Button("Find Owner", _ -> search());
		button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		button.addClickShortcut(Key.ENTER);
		var toolbar = new HorizontalLayout(search, button, PageParts.link("Add Owner", "owners/new"));
		toolbar.setAlignItems(Alignment.BASELINE);

		grid.addColumn(row -> row.owner().fullName()).setHeader("Name").setAutoWidth(true);
		grid.addColumn(row -> row.owner().address()).setHeader("Address").setAutoWidth(true);
		grid.addColumn(row -> row.owner().city()).setHeader("City").setAutoWidth(true);
		grid.addColumn(row -> row.owner().telephone()).setHeader("Telephone").setAutoWidth(true);
		grid.addColumn(row -> row.pets()).setHeader("Pets").setAutoWidth(true);
		grid.addItemClickListener(event -> open(event.getItem()));
		grid.setSizeFull();
		grid.setVisible(false);

		add(PageParts.heading("Find Owners"), toolbar, grid);
		setFlexGrow(1, grid);
	}

	// The list is visible only after a search that finds rows; a row that is the only one opens.
	private void search() {
		var text = search.getValue().strip();
		int count = ownerRepository.findOwnersCount(text);
		search.setErrorMessage("not found");
		search.setInvalid(count == 0);
		if (count == 1) {
			ownerRepository.findOwners(text, 0, 1).forEach(this::open);
			return;
		}
		grid.setVisible(count > 0);
		grid.setItems(query -> ownerRepository.findOwners(text, query.getOffset(), query.getLimit()).stream(),
				_ -> ownerRepository.findOwnersCount(text));
	}

	private void open(OwnerListing row) {
		getUI().ifPresent(ui -> ui.navigate("owners/" + row.owner().id()));
	}

}

package ai.unifiedprocess.petclinic.visit.ui;

import ai.unifiedprocess.petclinic.core.ui.PageParts;
import ai.unifiedprocess.petclinic.core.ui.RowNotFoundException;
import ai.unifiedprocess.petclinic.owner.domain.Owner;
import ai.unifiedprocess.petclinic.owner.domain.OwnerRepository;
import ai.unifiedprocess.petclinic.pet.domain.Pet;
import ai.unifiedprocess.petclinic.pet.domain.PetRepository;
import ai.unifiedprocess.petclinic.visit.domain.VisitRepository;
import ai.unifiedprocess.petclinic.core.ui.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import java.time.format.DateTimeFormatter;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Route(value = "owners/:ownerId/pets/:petId/visits/new", layout = MainLayout.class)
@PageTitle("Add Visit")
public class BookVisitForPetView extends VerticalLayout implements BeforeEnterObserver {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

	private final transient VisitRepository visitRepository;

	private final transient OwnerRepository ownerRepository;

	private final transient PetRepository petRepository;

	private final VisitForm form;

	private Owner owner;

	private Pet pet;

	public BookVisitForPetView(VisitRepository visitRepository, OwnerRepository ownerRepository, PetRepository petRepository) {
		this.visitRepository = visitRepository;
		this.ownerRepository = ownerRepository;
		this.petRepository = petRepository;
		this.form = new VisitForm();
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		owner = event.getRouteParameters()
			.getInteger("ownerId")
			.flatMap(ownerRepository::findById)
			.orElseThrow(() -> new RowNotFoundException("Owner not found"));
		pet = event.getRouteParameters()
			.getInteger("petId")
			.flatMap(petRepository::findById)
			.filter(row -> row.ownerId().equals(owner.id()))
			.orElseThrow(() -> new RowNotFoundException("Pet not found"));
		removeAll();
		show();
	}

	private void show() {
		add(PageParts.heading("Add Visit"));
		add(PageParts.secondary("Pet: " + pet.name()));
		var submit = new Button("Add Visit", _ -> save());
		submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		add(form, new HorizontalLayout(submit, PageParts.link("Cancel", "owners/" + pet.ownerId())));
		add(PageParts.rows(visitRepository.findByPet(pet.id()), visit -> new Paragraph(DATE.format(visit.visitDate()) + " — " + visit.description()), "(no visits yet)"));
	}

	private void save() {
		var entered = form.read(pet.id());
		if (entered.isEmpty()) {
			return;
		}
		visitRepository.insert(entered.get());
		Notification.show("Your visit has been booked");
		getUI().ifPresent(ui -> ui.navigate("owners/" + pet.ownerId()));
	}

}

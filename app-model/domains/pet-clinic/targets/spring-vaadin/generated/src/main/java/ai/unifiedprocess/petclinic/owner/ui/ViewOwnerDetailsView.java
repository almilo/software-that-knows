package ai.unifiedprocess.petclinic.owner.ui;

import ai.unifiedprocess.petclinic.core.ui.PageParts;
import ai.unifiedprocess.petclinic.core.ui.RowNotFoundException;
import ai.unifiedprocess.petclinic.owner.domain.Owner;
import ai.unifiedprocess.petclinic.owner.domain.OwnerRepository;
import ai.unifiedprocess.petclinic.pet.domain.Pet;
import ai.unifiedprocess.petclinic.pet.domain.PetRepository;
import ai.unifiedprocess.petclinic.visit.domain.VisitRepository;
import ai.unifiedprocess.petclinic.core.ui.MainLayout;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import java.time.format.DateTimeFormatter;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Route(value = "owners/:ownerId", layout = MainLayout.class)
@PageTitle("Owner Information")
public class ViewOwnerDetailsView extends VerticalLayout implements BeforeEnterObserver {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

	private final transient OwnerRepository ownerRepository;

	private final transient PetRepository petRepository;

	private final transient VisitRepository visitRepository;

	public ViewOwnerDetailsView(OwnerRepository ownerRepository, PetRepository petRepository, VisitRepository visitRepository) {
		this.ownerRepository = ownerRepository;
		this.petRepository = petRepository;
		this.visitRepository = visitRepository;
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		var owner = event.getRouteParameters()
			.getInteger("ownerId")
			.flatMap(ownerRepository::findById)
			.orElseThrow(() -> new RowNotFoundException("Owner not found"));
		removeAll();
		add(PageParts.heading("Owner Information"));
		add(new Paragraph(owner.fullName()));
		add(new Paragraph(owner.address()));
		add(new Paragraph(owner.city()));
		add(new Paragraph(owner.telephone()));
		add(new HorizontalLayout(PageParts.link("Add New Pet", "owners/" + owner.id() + "/pets/new"),
				PageParts.link("Edit Owner", "owners/" + owner.id() + "/edit")));
		add(new H3("Pets and Visits"));
		add(PageParts.rows(petRepository.findByOwner(owner.id()), pet -> petCard(owner, pet), ""));
	}

	private VerticalLayout petCard(Owner owner, Pet pet) {
		var card = new VerticalLayout(new H3(pet.name()), new Paragraph("Birth Date: " + DATE.format(pet.birthDate())), new Paragraph("Type: " + pet.type().name()));
		card.addClassName("pet-card");
		card.setPadding(false);
		card.setSpacing(false);
		card.add(new HorizontalLayout(PageParts.link("Add Visit", "owners/" + owner.id() + "/pets/" + pet.id() + "/visits/new"),
				PageParts.link("Edit Pet", "owners/" + owner.id() + "/pets/" + pet.id() + "/edit")));
		card.add(PageParts.rows(visitRepository.findByPet(pet.id()), visit -> new Paragraph(DATE.format(visit.visitDate()) + " — " + visit.description()), "(no visits yet)"));
		return card;
	}

}

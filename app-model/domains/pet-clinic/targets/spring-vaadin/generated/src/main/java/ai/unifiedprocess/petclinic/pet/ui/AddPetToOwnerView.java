package ai.unifiedprocess.petclinic.pet.ui;

import ai.unifiedprocess.petclinic.core.ui.PageParts;
import ai.unifiedprocess.petclinic.core.ui.RowNotFoundException;
import ai.unifiedprocess.petclinic.owner.domain.Owner;
import ai.unifiedprocess.petclinic.owner.domain.OwnerRepository;
import ai.unifiedprocess.petclinic.pet.domain.PetRepository;
import ai.unifiedprocess.petclinic.core.ui.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Route(value = "owners/:ownerId/pets/new", layout = MainLayout.class)
@PageTitle("Add New Pet")
public class AddPetToOwnerView extends VerticalLayout implements BeforeEnterObserver {

	private final transient PetRepository petRepository;

	private final transient OwnerRepository ownerRepository;

	private final PetForm form;

	private Owner owner;

	public AddPetToOwnerView(PetRepository petRepository, OwnerRepository ownerRepository) {
		this.petRepository = petRepository;
		this.ownerRepository = ownerRepository;
		this.form = new PetForm(name -> this.petRepository.isNameTaken(name, owner.id()), this.petRepository.findAllTypes());
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		owner = event.getRouteParameters()
			.getInteger("ownerId")
			.flatMap(ownerRepository::findById)
			.orElseThrow(() -> new RowNotFoundException("Owner not found"));
		removeAll();
		show();
	}

	private void show() {
		add(PageParts.heading("Add New Pet"));
		add(PageParts.secondary("Owner: " + owner.fullName()));
		var submit = new Button("Add Pet", _ -> save());
		submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		add(form, new HorizontalLayout(submit, PageParts.link("Cancel", "owners/" + owner.id())));
	}

	private void save() {
		var entered = form.read(owner.id());
		if (entered.isEmpty()) {
			return;
		}
		var id = petRepository.insert(entered.get());
		if (id.isEmpty()) {
			form.refuseName();
			return;
		}
		Notification.show("New Pet has been Added");
		getUI().ifPresent(ui -> ui.navigate("owners/" + owner.id()));
	}

}

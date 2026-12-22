package ai.unifiedprocess.petclinic.owner.ui;

import ai.unifiedprocess.petclinic.core.ui.PageParts;
import ai.unifiedprocess.petclinic.owner.domain.OwnerRepository;
import ai.unifiedprocess.petclinic.core.ui.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Route(value = "owners/new", layout = MainLayout.class)
@PageTitle("Add Owner")
public class RegisterNewOwnerView extends VerticalLayout {

	private final transient OwnerRepository ownerRepository;

	private final OwnerForm form;

	public RegisterNewOwnerView(OwnerRepository ownerRepository) {
		this.ownerRepository = ownerRepository;
		this.form = new OwnerForm();
		show();
	}

	private void show() {
		add(PageParts.heading("Add Owner"));
		var submit = new Button("Add Owner", _ -> save());
		submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		add(form, new HorizontalLayout(submit, PageParts.link("Cancel", "owners/find")));
	}

	private void save() {
		var entered = form.read();
		if (entered.isEmpty()) {
			Notification.show("There was an error in creating the owner.");
			return;
		}
		var id = ownerRepository.insert(entered.get());
		Notification.show("New Owner Created");
		getUI().ifPresent(ui -> ui.navigate("owners/" + id));
	}

}

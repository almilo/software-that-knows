package ai.unifiedprocess.petclinic.owner.ui;

import ai.unifiedprocess.petclinic.owner.domain.Owner;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ReadOnlyHasValue;
import com.vaadin.flow.data.binder.ValidationException;

import java.util.Optional;
import java.util.regex.Pattern;

// The fields and their rules. A refused entry stays in its field, with the message of the rule.
// Generated from the knowledge model by PageGenerator. Do not change it here.
public class OwnerForm extends FormLayout {

	static final int NAME_LENGTH = 30;

	static final int ADDRESS_LENGTH = 255;

	static final int CITY_LENGTH = 80;

	private final Binder<Owner> binder = new Binder<>(Owner.class);

	private final TextField firstName = new TextField("First Name");

	private final TextField lastName = new TextField("Last Name");

	private final TextField address = new TextField("Address");

	private final TextField city = new TextField("City");

	private final TextField telephone = new TextField("Telephone");

	public OwnerForm() {
		firstName.setMaxLength(NAME_LENGTH);
		binder.forField(firstName)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("First name is required")
			.withValidator(value -> value.length() <= NAME_LENGTH, "At most 30 characters")
			.bind("firstName");
		lastName.setMaxLength(NAME_LENGTH);
		binder.forField(lastName)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("Last name is required")
			.withValidator(value -> value.length() <= NAME_LENGTH, "At most 30 characters")
			.bind("lastName");
		address.setMaxLength(ADDRESS_LENGTH);
		binder.forField(address)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("Address is required")
			.withValidator(value -> value.length() <= ADDRESS_LENGTH, "At most 255 characters")
			.bind("address");
		city.setMaxLength(CITY_LENGTH);
		binder.forField(city)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("City is required")
			.withValidator(value -> value.length() <= CITY_LENGTH, "At most 80 characters")
			.bind("city");
		binder.forField(telephone)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("Telephone is required")
			.withValidator(value -> Pattern.compile("^[0-9]{10}$").matcher(value).find(), "Telephone must be exactly 10 digits")
			.bind("telephone");
		binder.forField(new ReadOnlyHasValue<Integer>(_ -> {
		})).bind("id");
		add(firstName, lastName, address, city, telephone);
	}

	// The new row, or nothing when a rule refuses an entry.
	Optional<Owner> read() {
		try {
			var entered = binder.writeRecord();
			return Optional.of(new Owner(null, entered.firstName(), entered.lastName(), entered.address(), entered.city(), entered.telephone()));
		}
		catch (ValidationException e) {
			return Optional.empty();
		}
	}

}

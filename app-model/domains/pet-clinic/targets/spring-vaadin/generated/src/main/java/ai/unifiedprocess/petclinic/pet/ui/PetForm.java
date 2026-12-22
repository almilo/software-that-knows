package ai.unifiedprocess.petclinic.pet.ui;

import ai.unifiedprocess.petclinic.pet.domain.Pet;
import ai.unifiedprocess.petclinic.pet.domain.PetType;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ReadOnlyHasValue;
import com.vaadin.flow.data.binder.ValidationException;
import com.vaadin.flow.function.SerializablePredicate;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// The fields and their rules. A refused entry stays in its field, with the message of the rule.
// Generated from the knowledge model by PageGenerator. Do not change it here.
public class PetForm extends FormLayout {

	static final int NAME_LENGTH = 30;

	private final Binder<Pet> binder = new Binder<>(Pet.class);

	private final TextField name = new TextField("Name");

	private final DatePicker birthDate = new DatePicker("Birth Date");

	private final ComboBox<PetType> type = new ComboBox<>("Type");

	public PetForm(SerializablePredicate<String> nameTaken, List<PetType> typeChoices) {
		name.setMaxLength(NAME_LENGTH);
		binder.forField(name)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("required")
			.withValidator(value -> value.length() <= NAME_LENGTH, "At most 30 characters")
			.withValidator(value -> !nameTaken.test(value), "already exists")
			.bind("name");
		birthDate.setI18n(new DatePicker.DatePickerI18n().setBadInputErrorMessage("required").setDateFormat("yyyy-MM-dd"));
		binder.forField(birthDate)
			.asRequired("required")
			.withValidator(value -> !value.isAfter(LocalDate.now()), "invalid date")
			.bind("birthDate");
		type.setItems(typeChoices);
		type.setItemLabelGenerator(PetType::name);
		binder.forField(type)
			.asRequired("required")
			.bind("type");
		binder.forField(new ReadOnlyHasValue<Integer>(_ -> {
		})).bind("id");
		binder.forField(new ReadOnlyHasValue<Integer>(_ -> {
		})).bind("ownerId");
		add(name, birthDate, type);
	}

	// The new row, or nothing when a rule refuses an entry.
	Optional<Pet> read(Integer ownerId) {
		try {
			var entered = binder.writeRecord();
			return Optional.of(new Pet(null, entered.name(), entered.birthDate(), entered.type(), ownerId));
		}
		catch (ValidationException e) {
			return Optional.empty();
		}
	}

	void refuseName() {
		name.setErrorMessage("already exists");
		name.setInvalid(true);
	}

}

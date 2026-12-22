package ai.unifiedprocess.petclinic.visit.ui;

import ai.unifiedprocess.petclinic.visit.domain.Visit;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ReadOnlyHasValue;
import com.vaadin.flow.data.binder.ValidationException;

import java.time.LocalDate;
import java.util.Optional;

// The fields and their rules. A refused entry stays in its field, with the message of the rule.
// Generated from the knowledge model by PageGenerator. Do not change it here.
public class VisitForm extends FormLayout {

	static final int DESCRIPTION_LENGTH = 255;

	private final Binder<Visit> binder = new Binder<>(Visit.class);

	private final DatePicker visitDate = new DatePicker("Date");

	private final TextField description = new TextField("Description");

	public VisitForm() {
		visitDate.setI18n(new DatePicker.DatePickerI18n().setBadInputErrorMessage("required").setDateFormat("yyyy-MM-dd"));
		binder.forField(visitDate)
			.asRequired("required")
			.bind("visitDate");
		description.setMaxLength(DESCRIPTION_LENGTH);
		binder.forField(description)
			.withDefaultValidator(false)
			.withConverter(String::strip, value -> value)
			.asRequired("required")
			.withValidator(value -> value.length() <= DESCRIPTION_LENGTH, "At most 255 characters")
			.bind("description");
		binder.forField(new ReadOnlyHasValue<Integer>(_ -> {
		})).bind("id");
		binder.forField(new ReadOnlyHasValue<Integer>(_ -> {
		})).bind("petId");
		visitDate.setValue(LocalDate.now());
		add(visitDate, description);
	}

	// The new row, or nothing when a rule refuses an entry.
	Optional<Visit> read(Integer petId) {
		try {
			var entered = binder.writeRecord();
			return Optional.of(new Visit(null, entered.visitDate(), entered.description(), petId));
		}
		catch (ValidationException e) {
			return Optional.empty();
		}
	}

}

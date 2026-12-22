package ai.unifiedprocess.petclinic;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasLabel;
import com.vaadin.flow.component.HasValidation;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Generated from the scenarios of the knowledge model by PageTestGenerator. Do not change it
 * here: change the scenarios or the model, and generate again.
 * <p>
 * The expected results are the results of the reference engine for the same steps on the same
 * test data: the pages must show what the model says. "{today}" is the day of the test. Each
 * test is one transaction, which is rolled back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class ModelScenariosTest extends SpringBrowserlessTest {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

	// UC003RegisterNewOwnerTest.addingValidOwnerPersistsAndNavigatesToDetails
	// UC003RegisterNewOwnerTest.ownerIdIsAssignedByTheDatabase
	@Test
	@DisplayName("a complete form registers the owner and opens it")
	void register_owner() {
		open("owners/new");
		assertTexts();
		assertField("First Name", "");
		assertField("Last Name", "");
		assertField("Address", "");
		assertField("City", "");
		assertField("Telephone", "");
		open("owners/new");
		enterText("First Name", "Alice");
		enterText("Last Name", "Anderson");
		enterText("Address", "1 Main St");
		enterText("City", "Springfield");
		enterText("Telephone", "1234567890");
		click("Add Owner");
		assertNotifications("New Owner Created");
		assertTexts("Alice Anderson", "1 Main St", "Springfield", "1234567890", "Pets and Visits");
	}

	// UC003RegisterNewOwnerTest.correctedInputAfterValidationErrorRegistersTheOwner
	// UC003RegisterNewOwnerTest.telephoneMustBeTenDigits
	@Test
	@DisplayName("a telephone number has exactly 10 digits")
	void telephone_ten_digits() {
		open("owners/new");
		enterText("First Name", "Alice");
		enterText("Last Name", "Anderson");
		enterText("Address", "1 Main St");
		enterText("City", "Springfield");
		enterText("Telephone", "123");
		click("Add Owner");
		assertNotifications("There was an error in creating the owner.");
		assertErrors(Map.of("Telephone", "Telephone must be exactly 10 digits"));
		open("owners/new");
		enterText("First Name", "Alice");
		enterText("Last Name", "Anderson");
		enterText("Address", "1 Main St");
		enterText("City", "Springfield");
		enterText("Telephone", "12345678901");
		click("Add Owner");
		assertNotifications("There was an error in creating the owner.");
		assertErrors(Map.of("Telephone", "Telephone must be exactly 10 digits"));
		open("owners/new");
		enterText("First Name", "Alice");
		enterText("Last Name", "Anderson");
		enterText("Address", "1 Main St");
		enterText("City", "Springfield");
		enterText("Telephone", "+123456789");
		click("Add Owner");
		assertNotifications("There was an error in creating the owner.");
		assertErrors(Map.of("Telephone", "Telephone must be exactly 10 digits"));
		open("owners/new");
		enterText("First Name", "Alice");
		enterText("Last Name", "Anderson");
		enterText("Address", "1 Main St");
		enterText("City", "Springfield");
		enterText("Telephone", "1234567890");
		click("Add Owner");
		assertNotifications("New Owner Created");
		assertTexts("Alice Anderson", "1 Main St", "Springfield", "1234567890", "Pets and Visits");
	}

	// UC003RegisterNewOwnerTest.overLongValuesAreFieldErrorsNotConstraintViolations
	@Test
	@DisplayName("a text that is too long has a message on its field")
	void too_long() {
		open("owners/new");
		enterText("First Name", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
		enterText("Last Name", "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB");
		enterText("Address", "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDD");
		enterText("City", "CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC");
		enterText("Telephone", "1234567890");
		click("Add Owner");
		assertNotifications("There was an error in creating the owner.");
		assertErrors(Map.of("Address", "At most 255 characters", "City", "At most 80 characters", "First Name", "At most 30 characters", "Last Name", "At most 30 characters"));
	}

	// UC003RegisterNewOwnerTest.missingRequiredFieldsBlockCreation
	@Test
	@DisplayName("each empty field has a message, and no owner is stored")
	void missing_fields() {
		open("owners/new");
		enterText("First Name", "");
		enterText("Last Name", "  ");
		enterText("Address", "");
		enterText("City", "");
		enterText("Telephone", "");
		click("Add Owner");
		assertNotifications("There was an error in creating the owner.");
		assertErrors(Map.of("Address", "Address is required", "City", "City is required", "First Name", "First name is required", "Last Name", "Last name is required", "Telephone", "Telephone is required"));
		open("owners/find");
		enterText("Last name", "Ander");
		click("Find Owner");
		assertNoRows();
		assertErrors(Map.of("Last name", "not found"));
	}

	// UC003RegisterNewOwnerTest.spacesAreRemovedBeforeLengthAndTelephoneAreValidated
	// UC003RegisterNewOwnerTest.surroundingSpacesAreRemovedBeforeTheOwnerIsRecorded
	@Test
	@DisplayName("spaces around the values are removed before the checks")
	void spaces_removed() {
		open("owners/new");
		enterText("First Name", " Alice ");
		enterText("Last Name", "  BBBBBBBBBBBBBBBBBBBBBBBBBBBBBB  ");
		enterText("Address", "1 Main St");
		enterText("City", "Springfield");
		enterText("Telephone", " 1234567890 ");
		click("Add Owner");
		assertNotifications("New Owner Created");
		assertTexts("Alice BBBBBBBBBBBBBBBBBBBBBBBBBBBBBB", "1 Main St", "Springfield", "1234567890", "Pets and Visits");
		open("owners/find");
		enterText("Last name", "BBB");
		click("Find Owner");
		assertTexts("Alice BBBBBBBBBBBBBBBBBBBBBBBBBBBBBB", "1 Main St", "Springfield", "1234567890", "Pets and Visits");
	}

	// UC004FindOwnersByLastNameTest.firstNameDoesNotMatch
	@Test
	@DisplayName("a first name finds no owner")
	void not_the_first_name() {
		open("owners/find");
		enterText("Last name", "Betty");
		click("Find Owner");
		assertNoRows();
		assertErrors(Map.of("Last name", "not found"));
	}

	// UC004FindOwnersByLastNameTest.newSearchAfterNoMatchClearsTheErrorAndShowsTheResult
	@Test
	@DisplayName("a new search after no match shows its result")
	void search_again() {
		open("owners/find");
		enterText("Last name", "Zzz");
		click("Find Owner");
		assertNoRows();
		assertErrors(Map.of("Last name", "not found"));
		open("owners/find");
		enterText("Last name", "Dav");
		click("Find Owner");
		assertErrors(Map.of());
		assertRows(List.of(
				List.of("Betty Davis", "638 Cardinal Ave.", "Sun Prairie", "6085551749", "Basil"),
				List.of("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Iggy")));
	}

	// UC004FindOwnersByLastNameTest.exactlyOneMatchNavigatesDirectlyToOwnerDetails
	@Test
	@DisplayName("a search with one match opens the owner")
	void one_match_opens_the_owner() {
		open("owners/find");
		enterText("Last name", "Franklin");
		click("Find Owner");
		assertTexts("George Franklin", "110 W. Liberty St.", "Madison", "6085551023", "Pets and Visits", "Leo", "Birth Date: 2000-09-07", "Type: cat", "(no visits yet)");
	}

	// UC004FindOwnersByLastNameTest.noMatchAttachesNotFoundToLastNameField
	@Test
	@DisplayName("a search without a match says so")
	void no_match() {
		open("owners/find");
		enterText("Last name", "Zzz");
		click("Find Owner");
		assertNoRows();
		assertErrors(Map.of("Last name", "not found"));
	}

	// UC004FindOwnersByLastNameTest.substringThatIsNotAPrefixFindsNoOwner
	@Test
	@DisplayName("a text from the middle of a last name finds no owner")
	void not_inside_the_name() {
		open("owners/find");
		enterText("Last name", "avis");
		click("Find Owner");
		assertNoRows();
		assertErrors(Map.of("Last name", "not found"));
	}

	// UC004FindOwnersByLastNameTest.eachOwnersPetsAreListedAlphabetically
	// UC004FindOwnersByLastNameTest.emptyLastNameReturnsAllOwners
	// UC004FindOwnersByLastNameTest.lastNameOfOnlySpacesReturnsAllOwners
	// UC004FindOwnersByLastNameTest.ownersAreSortedByLastNameThenFirstName
	// UC004FindOwnersByLastNameTest.ownersListShowsEveryPetOfAnOwner
	@Test
	@DisplayName("an empty search lists every owner by last name, then first name, with all pets")
	void empty_search_lists_all() {
		open("owners/find");
		enterText("Last name", "");
		click("Find Owner");
		assertErrors(Map.of());
		assertRows(List.of(
				List.of("Jeff Black", "1450 Oak Blvd.", "Monona", "6085555387", "Lucky"),
				List.of("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Max Samantha"),
				List.of("Betty Davis", "638 Cardinal Ave.", "Sun Prairie", "6085551749", "Basil"),
				List.of("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Iggy"),
				List.of("Maria Escobito", "345 Maple St.", "Madison", "6085557683", "Mulligan"),
				List.of("Carlos Estaban", "2335 Independence La.", "Waunakee", "6085555487", "Lucky Sly"),
				List.of("George Franklin", "110 W. Liberty St.", "Madison", "6085551023", "Leo"),
				List.of("Peter McTavish", "2387 S. Fair Way", "Madison", "6085552765", "George"),
				List.of("Eduardo Rodriquez", "2693 Commerce St.", "McFarland", "6085558763", "Jewel Rosy"),
				List.of("David Schroeder", "2749 Blackhawk Trail", "Madison", "6085559435", "Freddy")));
		open("owners/find");
		enterText("Last name", "   ");
		click("Find Owner");
		assertErrors(Map.of());
		assertRows(List.of(
				List.of("Jeff Black", "1450 Oak Blvd.", "Monona", "6085555387", "Lucky"),
				List.of("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Max Samantha"),
				List.of("Betty Davis", "638 Cardinal Ave.", "Sun Prairie", "6085551749", "Basil"),
				List.of("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Iggy"),
				List.of("Maria Escobito", "345 Maple St.", "Madison", "6085557683", "Mulligan"),
				List.of("Carlos Estaban", "2335 Independence La.", "Waunakee", "6085555487", "Lucky Sly"),
				List.of("George Franklin", "110 W. Liberty St.", "Madison", "6085551023", "Leo"),
				List.of("Peter McTavish", "2387 S. Fair Way", "Madison", "6085552765", "George"),
				List.of("Eduardo Rodriquez", "2693 Commerce St.", "McFarland", "6085558763", "Jewel Rosy"),
				List.of("David Schroeder", "2749 Blackhawk Trail", "Madison", "6085559435", "Freddy")));
	}

	// UC004FindOwnersByLastNameTest.surroundingSpacesInTheSearchTermAreIgnored
	@Test
	@DisplayName("spaces around the search text are ignored")
	void search_ignores_spaces() {
		open("owners/find");
		enterText("Last name", "  Dav ");
		click("Find Owner");
		assertErrors(Map.of());
		assertRows(List.of(
				List.of("Betty Davis", "638 Cardinal Ave.", "Sun Prairie", "6085551749", "Basil"),
				List.of("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Iggy")));
	}

	// UC004FindOwnersByLastNameTest.ownersListShowsNameAddressCityTelephoneAndPets
	// UC004FindOwnersByLastNameTest.prefixSearchReturnsMatchingOwners
	@Test
	@DisplayName("the beginning of a last name finds the owners")
	void prefix_finds_owners() {
		open("owners/find");
		enterText("Last name", "Dav");
		click("Find Owner");
		assertErrors(Map.of());
		assertRows(List.of(
				List.of("Betty Davis", "638 Cardinal Ave.", "Sun Prairie", "6085551749", "Basil"),
				List.of("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Iggy")));
	}

	// UC004FindOwnersByLastNameTest.prefixSearchIgnoresCase
	@Test
	@DisplayName("the search ignores case")
	void prefix_ignores_case() {
		open("owners/find");
		enterText("Last name", "dAv");
		click("Find Owner");
		assertErrors(Map.of());
		assertRows(List.of(
				List.of("Betty Davis", "638 Cardinal Ave.", "Sun Prairie", "6085551749", "Basil"),
				List.of("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Iggy")));
	}

	@Test
	@DisplayName("a pet without visits")
	void details_without_visits() {
		open("owners/3");
		assertTexts("Eduardo Rodriquez", "2693 Commerce St.", "McFarland", "6085558763", "Pets and Visits", "Jewel", "Birth Date: 2000-03-07", "Type: dog", "(no visits yet)", "Rosy", "Birth Date: 2001-04-17", "Type: dog", "(no visits yet)");
	}

	// UC005ViewOwnerDetailsTest.unknownOwnerRoutesToErrorView
	@Test
	@DisplayName("an owner that does not exist")
	void unknown_owner() {
		open("owners/9999");
		assertTexts("Owner not found");
	}

	// UC005ViewOwnerDetailsTest.ownerDetailsShowNameAddressCityAndTelephone
	// UC005ViewOwnerDetailsTest.petsAreListedAlphabeticallyByName
	// UC005ViewOwnerDetailsTest.visitsForEachPetAreListedChronologically
	@Test
	@DisplayName("the owner, the pets by name and the visits by date")
	void details_with_visits() {
		open("owners/6");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
	}

	// UC005ViewOwnerDetailsTest.visitsOnTheSameDateAreListedInBookingOrder
	@Test
	@DisplayName("visits on the same date are in the order of booking")
	void visits_on_one_day() {
		open("owners/6/pets/8/visits/new");
		enterDate("Date", "2012-05-01");
		enterText("Description", "second look");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "2012-05-01 — second look", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
		open("owners/6/pets/8/visits/new");
		enterDate("Date", "2012-05-01");
		enterText("Description", "bandage");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "2012-05-01 — second look", "2012-05-01 — bandage", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
		open("owners/6");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "2012-05-01 — second look", "2012-05-01 — bandage", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
	}

	// UC007AddPetToOwnerTest.addingValidPetPersistsAndReturnsToOwnerDetails
	// UC007AddPetToOwnerTest.petTypesAreOfferedAlphabetically
	@Test
	@DisplayName("a complete form adds the pet and shows the owner")
	void add_pet() {
		open("owners/4/pets/new");
		assertTexts("Owner: Harold Davis");
		assertField("Name", "");
		assertField("Birth Date", "");
		assertField("Type", "", "bird", "cat", "dog", "hamster", "lizard", "snake");
		open("owners/4/pets/new");
		enterText("Name", "Bella");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications("New Pet has been Added");
		assertTexts("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Pets and Visits", "Bella", "Birth Date: 2020-01-15", "Type: dog", "(no visits yet)", "Iggy", "Birth Date: 2000-11-30", "Type: lizard", "(no visits yet)");
	}

	// UC007AddPetToOwnerTest.futureBirthDateIsRejected
	@Test
	@DisplayName("a date of birth after today is refused, today is accepted")
	void birth_date_in_the_future() {
		open("owners/4/pets/new");
		enterText("Name", "Bella");
		enterDate("Birth Date", "2099-12-31");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications();
		assertErrors(Map.of("Birth Date", "invalid date"));
		open("owners/4/pets/new");
		enterText("Name", "Bella");
		enterDate("Birth Date", "{today}");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications("New Pet has been Added");
		assertTexts("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Pets and Visits", "Bella", "Birth Date: {today}", "Type: dog", "(no visits yet)", "Iggy", "Birth Date: 2000-11-30", "Type: lizard", "(no visits yet)");
	}

	// UC007AddPetToOwnerTest.overLongNameIsAFieldErrorAndKeepsTheOtherEntries
	@Test
	@DisplayName("a name that is too long has a message on its field")
	void pet_name_too_long() {
		open("owners/4/pets/new");
		enterText("Name", "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications();
		assertErrors(Map.of("Name", "At most 30 characters"));
	}

	// UC007AddPetToOwnerTest.duplicatePetNameForOwnerIsRejected
	// UC007AddPetToOwnerTest.duplicatePetNameIsRejectedWhateverTheCase
	// UC007AddPetToOwnerTest.petNameWithSurroundingSpacesIsStillADuplicate
	@Test
	@DisplayName("an owner cannot have two pets with the same name, whatever the case and the spaces")
	void same_name() {
		open("owners/6/pets/new");
		enterText("Name", "Max");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications();
		assertErrors(Map.of("Name", "already exists"));
		open("owners/6/pets/new");
		enterText("Name", "mAX");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications();
		assertErrors(Map.of("Name", "already exists"));
		open("owners/6/pets/new");
		enterText("Name", " Max ");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications();
		assertErrors(Map.of("Name", "already exists"));
		open("owners/6");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
	}

	// UC007AddPetToOwnerTest.unknownOwnerRoutesToErrorView
	@Test
	@DisplayName("an owner that does not exist")
	void pet_for_unknown_owner() {
		open("owners/9999/pets/new");
		assertTexts("Owner not found");
	}

	// UC007AddPetToOwnerTest.blankNameBlocksCreation
	// UC007AddPetToOwnerTest.missingBirthDateBlocksCreation
	// UC007AddPetToOwnerTest.missingTypeBlocksCreation
	@Test
	@DisplayName("each empty field has a message")
	void pet_missing_fields() {
		open("owners/4/pets/new");
		enterText("Name", "   ");
		click("Add Pet");
		assertNotifications();
		assertErrors(Map.of("Birth Date", "required", "Name", "required", "Type", "required"));
	}

	// UC007AddPetToOwnerTest.maximumLengthIsCheckedAfterSurroundingSpacesAreRemoved
	// UC007AddPetToOwnerTest.surroundingSpacesAreRemovedFromThePetName
	@Test
	@DisplayName("spaces around the name are removed before the length is checked")
	void pet_spaces_removed() {
		open("owners/4/pets/new");
		enterText("Name", "  NNNNNNNNNNNNNNNNNNNNNNNNNNNNNN ");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications("New Pet has been Added");
		assertTexts("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Pets and Visits", "Iggy", "Birth Date: 2000-11-30", "Type: lizard", "(no visits yet)", "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNN", "Birth Date: 2020-01-15", "Type: dog", "(no visits yet)");
	}

	// UC007AddPetToOwnerTest.petNameUsedByAnotherOwnerIsAccepted
	@Test
	@DisplayName("two owners can have pets with the same name")
	void same_name_other_owner() {
		open("owners/4/pets/new");
		enterText("Name", "Max");
		enterDate("Birth Date", "2020-01-15");
		choose("Type", "dog");
		click("Add Pet");
		assertNotifications("New Pet has been Added");
		assertTexts("Harold Davis", "563 Friendly St.", "Windsor", "6085553198", "Pets and Visits", "Iggy", "Birth Date: 2000-11-30", "Type: lizard", "(no visits yet)", "Max", "Birth Date: 2020-01-15", "Type: dog", "(no visits yet)");
	}

	// UC009BookVisitForPetTest.overLongDescriptionIsAFieldErrorAndKeepsEveryValue
	// UC009BookVisitForPetTest.surroundingSpacesAreRemovedBeforeTheLengthIsChecked
	@Test
	@DisplayName("a description that is too long has a message; the length is counted without the spaces around it")
	void description_too_long() {
		open("owners/6/pets/8/visits/new");
		enterText("Description", "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx");
		click("Add Visit");
		assertNotifications();
		assertErrors(Map.of("Description", "At most 255 characters"));
		open("owners/6/pets/8/visits/new");
		enterText("Description", " xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx ");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "{today} — xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
	}

	// UC009BookVisitForPetTest.mismatchedOwnerAndPetRoutesToErrorView
	// UC009BookVisitForPetTest.unknownOwnerRoutesToErrorView
	// UC009BookVisitForPetTest.unknownPetRoutesToErrorView
	@Test
	@DisplayName("a pet is reached only through its owner")
	void pet_of_another_owner() {
		open("owners/1/pets/8/visits/new");
		assertTexts("Pet not found");
		open("owners/6/pets/9999/visits/new");
		assertTexts("Pet not found");
		open("owners/9999/pets/8/visits/new");
		assertTexts("Owner not found");
	}

	// UC009BookVisitForPetTest.pastAndFutureVisitDatesAreAccepted
	// UC009BookVisitForPetTest.visitDateBeforeThePetsBirthDateIsAccepted
	// UC009BookVisitForPetTest.visitFormShowsFutureDatedVisitsToo
	@Test
	@DisplayName("a visit can be on any date, also before the pet was born")
	void any_date() {
		open("owners/6/pets/8/visits/new");
		enterDate("Date", "1990-01-01");
		enterText("Description", "before the birth");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "1990-01-01 — before the birth", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
		open("owners/6/pets/8/visits/new");
		enterDate("Date", "2099-06-30");
		enterText("Description", "appointment");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "1990-01-01 — before the birth", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "2099-06-30 — appointment", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
		open("owners/6/pets/8/visits/new");
		assertTexts("Pet: Max", "1990-01-01 — before the birth", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "2099-06-30 — appointment");
		assertField("Date", "{today}");
		assertField("Description", "");
	}

	// UC009BookVisitForPetTest.bookingVisitPersistsAndReturnsToOwnerDetails
	@Test
	@DisplayName("a visit is booked for today if the date does not change")
	void book_visit() {
		open("owners/6/pets/8/visits/new");
		assertTexts("Pet: Max", "2009-06-04 — neutered", "2011-03-04 — rabies shot");
		assertField("Date", "{today}");
		assertField("Description", "");
		open("owners/6/pets/8/visits/new");
		enterText("Description", "checkup");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "{today} — checkup", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
	}

	// UC009BookVisitForPetTest.clearedDateIsRejectedAndKeepsTheDescription
	@Test
	@DisplayName("a visit needs a date")
	void date_required() {
		open("owners/6/pets/8/visits/new");
		enterDate("Date", "");
		enterText("Description", "checkup");
		click("Add Visit");
		assertNotifications();
		assertErrors(Map.of("Date", "required"));
	}

	// UC009BookVisitForPetTest.blankDescriptionIsRejectedThenBookedAfterCorrection
	// UC009BookVisitForPetTest.blankDescriptionPersistsNoVisit
	// UC009BookVisitForPetTest.whitespaceOnlyDescriptionIsRejected
	@Test
	@DisplayName("a visit needs a description")
	void description_required() {
		open("owners/6/pets/8/visits/new");
		enterText("Description", "");
		click("Add Visit");
		assertNotifications();
		assertErrors(Map.of("Description", "required"));
		open("owners/6/pets/8/visits/new");
		enterText("Description", "   ");
		click("Add Visit");
		assertNotifications();
		assertErrors(Map.of("Description", "required"));
		open("owners/6/pets/8/visits/new");
		enterText("Description", "checkup");
		click("Add Visit");
		assertNotifications("Your visit has been booked");
		assertTexts("Jean Coleman", "105 N. Lake St.", "Monona", "6085552654", "Pets and Visits", "Max", "Birth Date: 1995-09-04", "Type: cat", "2009-06-04 — neutered", "2011-03-04 — rabies shot", "{today} — checkup", "Samantha", "Birth Date: 1995-09-04", "Type: cat", "2008-09-04 — spayed", "2010-03-04 — rabies shot");
	}

	private void open(String path) {
		find(Notification.class).all().forEach(Notification::close);
		UI.getCurrent().navigate(path);
	}

	private void click(String button) {
		test(find(Button.class).withText(button).single()).click();
	}

	// The value is set past the browser, which would stop at the longest text.
	private void enterText(String field, String value) {
		find(TextField.class).withCaption(field).single().setValue(value);
	}

	private void enterDate(String field, String value) {
		find(DatePicker.class).withCaption(field).single().setValue(value.isEmpty() ? null : LocalDate.parse(today(value), DATE));
	}

	private void choose(String field, String value) {
		var choice = find(ComboBox.class).withCaption(field).single();
		if (value.isEmpty()) {
			choice.clear();
		}
		else {
			test(choice).selectItem(value);
		}
	}

	// The texts of the page, in their order.
	private void assertTexts(String... expected) {
		var page = (Component) UI.getCurrent().getInternals().getActiveRouterTargetsChain().getFirst();
		assertThat(components(page).flatMap(component -> switch (component) {
			case H3 title -> Stream.of(title.getText());
			case Paragraph paragraph -> Stream.of(paragraph.getText());
			default -> Stream.empty();
		}).toList()).isEqualTo(Stream.of(expected).map(ModelScenariosTest::today).toList());
	}

	private void assertRows(List<List<String>> expected) {
		var grid = find(Grid.class).single();
		int columns = grid.getColumns().size();
		assertThat(IntStream.range(0, test(grid).size())
			.mapToObj(row -> IntStream.range(0, columns).mapToObj(column -> test(grid).getCellText(row, column)).toList())
			.toList()).isEqualTo(expected);
	}

	private void assertNoRows() {
		assertThat(find(Grid.class).all()).as("a visible list").isEmpty();
	}

	private void assertNotifications(String... expected) {
		assertThat(find(Notification.class).all().stream().map(notification -> test(notification).getText()).toList()).containsExactly(expected);
	}

	// The messages on the fields, by the name of the field.
	private void assertErrors(Map<String, String> expected) {
		assertThat(components(UI.getCurrent()).filter(HasValidation.class::isInstance)
			.filter(field -> ((HasValidation) field).isInvalid())
			.collect(Collectors.toMap(field -> ((HasLabel) field).getLabel(), field -> ((HasValidation) field).getErrorMessage())))
			.isEqualTo(expected);
	}

	private void assertField(String field, String expected, String... choices) {
		var found = components(UI.getCurrent()).filter(component -> component instanceof HasLabel label && field.equals(label.getLabel())).toList();
		assertThat(found).as("the field " + field).hasSize(1);
		assertThat(switch (found.getFirst()) {
			case TextField text -> text.getValue();
			case DatePicker date -> date.getValue() == null ? "" : DATE.format(date.getValue());
			case ComboBox<?> choice -> {
				assertThat(labels(choice)).containsExactly(choices);
				yield choice.getValue() == null ? "" : "a choice";
			}
			default -> "not a field";
		}).as("the value of " + field).isEqualTo(today(expected));
	}

	private static <T> List<String> labels(ComboBox<T> choice) {
		return choice.getListDataView().getItems().map(choice.getItemLabelGenerator()).toList();
	}

	private static Stream<Component> components(Component component) {
		return Stream.concat(Stream.of(component), component.getChildren().flatMap(ModelScenariosTest::components));
	}

	private static String today(String text) {
		return text.replace("{today}", DATE.format(LocalDate.now()));
	}

}

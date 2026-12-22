package ai.unifiedprocess.petclinic.owner.ui;

import com.vaadin.flow.router.RouteParameters;

import java.util.Map;

// Written by hand, for the original tests only: they name the parts of an address with this class of the
// original application. The generated pages use the address of the mapping.
public final class OwnerRouteParameters {

	public static final String OWNER_ID = "ownerId";

	public static final String PET_ID = "petId";

	private OwnerRouteParameters() {
	}

	public static RouteParameters forOwner(Integer ownerId) {
		return new RouteParameters(OWNER_ID, ownerId.toString());
	}

	public static RouteParameters forPet(Integer ownerId, Integer petId) {
		return new RouteParameters(Map.of(OWNER_ID, ownerId.toString(), PET_ID, petId.toString()));
	}

}

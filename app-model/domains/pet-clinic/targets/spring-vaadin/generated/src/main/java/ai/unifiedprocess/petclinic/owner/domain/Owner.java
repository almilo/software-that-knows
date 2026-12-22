package ai.unifiedprocess.petclinic.owner.domain;

import java.io.Serializable;

// Generated from the knowledge model by PageGenerator. Do not change it here.
public record Owner(Integer id, String firstName, String lastName, String address, String city, String telephone) implements Serializable {

	public String fullName() {
		return firstName + " " + lastName;
	}

}

package ai.unifiedprocess.petclinic.pet.domain;

import java.io.Serializable;
import java.time.LocalDate;

// Generated from the knowledge model by PageGenerator. Do not change it here.
public record Pet(Integer id, String name, LocalDate birthDate, PetType type, Integer ownerId) implements Serializable {

}

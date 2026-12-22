package ai.unifiedprocess.petclinic.visit.domain;

import java.io.Serializable;
import java.time.LocalDate;

// Generated from the knowledge model by PageGenerator. Do not change it here.
public record Visit(Integer id, LocalDate visitDate, String description, Integer petId) implements Serializable {

}

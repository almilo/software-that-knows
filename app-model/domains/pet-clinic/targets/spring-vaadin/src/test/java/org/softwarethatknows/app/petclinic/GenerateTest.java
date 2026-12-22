package org.softwarethatknows.app.petclinic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.springvaadin.Generate;

class GenerateTest {

    // The same model gives the same files. Each load gives the blank nodes new ids, and Jena lists
    // statements in an order that depends on them: a generator that follows that order fails here.
    @Test
    void theSameModelGivesTheSameFiles() {
        var first = generate();
        for (int run = 0; run < 4; run++) assertEquals(first, generate(), "run " + (run + 2));
    }

    // The module runs in domains/pet-clinic/targets/spring-vaadin.
    private static Map<String, String> generate() {
        return Generate.files(Rdf.read(List.of("../../../../core/vocabulary/app.ttl", "../../model/pet-clinic.ttl")),
                Rdf.read(List.of("mapping.ttl")), Rdf.read(List.of("../../data/seed-data.ttl")),
                Rdf.read(List.of("../../model/scenarios.ttl")), List.of("UC-003", "UC-004", "UC-005", "UC-007", "UC-009"));
    }
}

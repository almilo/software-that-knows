package org.softwarethatknows.app.petclinic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.DomainTest;
import org.softwarethatknows.app.core.Engine;

// The Pet Clinic on the reference engine, with the test data of the finished application. The scenarios
// repeat the original tests of its use cases (sc:basedOn), and scenarios.expected.txt has the results
// that those tests expect.
class PetClinicTest extends DomainTest {

    // The module runs in domains/pet-clinic/engine-tests.
    private static final Path DOMAIN = Path.of("..");

    PetClinicTest() {
        super(Path.of("../../../core/vocabulary/app.ttl"), DOMAIN.resolve("model/pet-clinic.ttl"),
                DOMAIN.resolve("data/seed-data.ttl"), DOMAIN.resolve("model/scenarios.ttl"),
                DOMAIN.resolve("model/scenarios.expected.txt"));
    }

    // Two tests of UC-004 that begin with other data. Not scenarios: a step cannot remove data.

    @Test
    void emptyLastNameWithNoOwnerRecordedAttachesNotFound() {
        var found = new Engine(knowledge, ModelFactory.createDefaultModel()).view(pc("FindOwners"), null, "");
        assertEquals(List.of(), found.rows());
        assertEquals("not found", found.emptyMessage());
    }

    @Test
    void emptyLastNameWithOneOwnerRecordedNavigatesToOwnerDetails() {
        var one = ModelFactory.createDefaultModel()
                .add(data.getResource("https://example.org/data#owner-1").listProperties());
        var page = new Engine(knowledge, one).view(pc("FindOwners"), null, "").opens().orElseThrow();
        assertEquals(pc("OwnerDetails"), page.part());
        assertEquals("George Franklin", page.fields().getFirst().value());
    }

    private static Resource pc(String name) {
        return ResourceFactory.createResource("https://example.org/pet-clinic#" + name);
    }
}

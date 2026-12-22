package org.softwarethatknows.app.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

// The ids that the page of Prose takes, on the fixture of the core.
class ProseTest {

    static final Prose PROSE = new Prose(FixtureTest.KNOWLEDGE.model(), FixtureTest.FIXTURE);

    @Test
    void aRequirementNamesItself() {
        assertEquals(List.of("R-3", "R-1"), PROSE.requirementIds(List.of("R-3", "R-1")));
    }

    @Test
    void aUseCaseNamesTheRequirementsOfItsViewAndItsActions() {
        assertEquals(List.of("R-2", "R-3"), PROSE.requirementIds(List.of("UC-2", "UC-3")));
    }

    @Test
    void aRequirementIsNamedOnce() {
        assertEquals(List.of("R-2"), PROSE.requirementIds(List.of("R-2", "UC-2")));
    }

    @Test
    void anUnknownIdListsTheIdsThatExist() {
        var error = assertThrows(IllegalArgumentException.class, () -> PROSE.requirementIds(List.of("X-1")));
        assertTrue(error.getMessage().contains("Requirements: R-1 R-2 R-3 R-4"), error.getMessage());
        assertTrue(error.getMessage().contains("Use cases: UC-1 UC-2 UC-3"), error.getMessage());
    }
}

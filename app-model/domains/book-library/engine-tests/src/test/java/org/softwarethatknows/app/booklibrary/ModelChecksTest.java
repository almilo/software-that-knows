package org.softwarethatknows.app.booklibrary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.softwarethatknows.app.core.ModelChecks;

// The checks of the core (ModelChecks) on the Book Library model.
class ModelChecksTest {

    @TestFactory
    Stream<DynamicTest> theModelPassesEveryCheck() {
        return ModelChecks.ALL.stream().map(check -> DynamicTest.dynamicTest(check.name(),
                () -> assertEquals(List.of(), ModelChecks.violations(BookLibraryModelTest.KNOWLEDGE.model(), check))));
    }
}

package org.softwarethatknows.app.core;

import java.nio.file.Path;

// The engine on the second fixture of the core (core/fixture-forms): forms, without sign-in.
public class FormsFixtureTest extends DomainTest {

    // The modules of the core run in core/<module>.
    public static final Path FIXTURE = Path.of("../fixture-forms");

    FormsFixtureTest() {
        super(FixtureTest.VOCABULARY, FIXTURE.resolve("model.ttl"), FIXTURE.resolve("data.ttl"), FIXTURE.resolve("scenarios.ttl"),
                FIXTURE.resolve("scenarios.expected.txt"));
    }
}

package org.softwarethatknows.app.core;

import java.nio.file.Path;

// The engine on the fixture of the core (core/fixture): a small model without a domain.
public class FixtureTest extends DomainTest {

    // The modules of the core run in core/<module>.
    public static final Path FIXTURE = Path.of("../fixture");
    public static final Path VOCABULARY = Path.of("../vocabulary/app.ttl");

    FixtureTest() {
        super(VOCABULARY, FIXTURE.resolve("model.ttl"), FIXTURE.resolve("data.ttl"), FIXTURE.resolve("scenarios.ttl"),
                FIXTURE.resolve("scenarios.expected.txt"));
    }
}

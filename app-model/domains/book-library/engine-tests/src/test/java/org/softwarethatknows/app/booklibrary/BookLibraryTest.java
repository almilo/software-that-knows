package org.softwarethatknows.app.booklibrary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.DomainTest;
import org.softwarethatknows.app.core.Engine;
import org.softwarethatknows.app.core.Rdf;

// The Book Library on the reference engine, with the test data of the tutorial's finished application.
// The scenarios repeat the tutorial's tests of UC-001 to UC-003 (sc:basedOn), and
// scenarios.expected.txt has the results that those tests expect.
class BookLibraryTest extends DomainTest {

    // The module runs in domains/book-library/engine-tests.
    private static final Path DOMAIN = Path.of("..");

    BookLibraryTest() {
        super(Path.of("../../../core/vocabulary/app.ttl"), DOMAIN.resolve("model/book-library.ttl"),
                DOMAIN.resolve("data/tutorial-data.ttl"), DOMAIN.resolve("model/scenarios.ttl"),
                DOMAIN.resolve("model/scenarios.expected.txt"));
    }

    // UC001SearchCatalogTest.empty_catalog_shows_the_message. Not a scenario: a step cannot remove data.
    @Test
    void emptyCatalogShowsTheMessage() {
        var accounts = ModelFactory.createDefaultModel();
        Rdf.subjects(data, null, lib("Account")).forEach(account -> accounts.add(account.listProperties()));
        var catalog = new Engine(knowledge, accounts)
                .view(lib("SearchCatalog"), ResourceFactory.createResource("https://example.org/data#user-911"), "");
        assertEquals(List.of(), catalog.rows());
        assertEquals("The catalog contains no books yet.", catalog.emptyMessage());
    }

    private static Resource lib(String name) {
        return ResourceFactory.createResource("https://example.org/book-library#" + name);
    }
}

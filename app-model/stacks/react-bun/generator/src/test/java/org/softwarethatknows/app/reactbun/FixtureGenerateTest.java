package org.softwarethatknows.app.reactbun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Rdf;
import org.softwarethatknows.app.relational.Unsupported;

// The generator on the fixture of the core (core/fixture): it needs no domain. The test of the application that it
// writes is stacks/react-bun/test.sh.
class FixtureGenerateTest {

    // The module runs in stacks/react-bun/generator.
    static final Path VOCABULARY = Path.of("../../../core/vocabulary/app.ttl");
    static final Path FIXTURE = Path.of("../../../core/fixture");

    @Test
    void theSameModelGivesTheSameFiles() {
        var first = generate("", "");
        for (int run = 0; run < 4; run++) assertEquals(first, generate("", ""), "run " + (run + 2));
    }

    // No project has the table of the accounts already, so the migration creates it too.
    @Test
    void theMigrationCreatesATableForEachEntityAndForTheAccounts() {
        var sql = generate("", "").get("src/generated/migration.sql");
        assertEquals(List.of("account", "holder", "item", "hold"), sql.lines().filter(line -> line.startsWith("CREATE TABLE "))
                .map(line -> line.substring("CREATE TABLE ".length())).toList());
        assertTrue(sql.contains("CHECK (role IN ('HOLDER', 'KEEPER'))"), sql);
    }

    @Test
    void itWritesEveryViewAndActionAndEveryScenario() {
        var files = generate("", "");
        assertEquals(List.of("Items", "OpenHolds", "ReleaseHold", "TakeItem"), names(files.get("src/generated/application.ts")));
        assertEquals(List.of("account_without_a_holder_record", "hold_limit_reached", "hold_of_another_holder",
                "items_in_the_root_order", "keeper_cannot_take", "no_free_unit", "open_holds_of_the_holder",
                "release_then_take_again", "released_hold", "search_matches_a_part_of_the_code",
                "take_a_free_unit"), names(files.get("src/generated/scenarios.ts")).stream().filter(name -> name.contains("_")).toList());
    }

    // The client knows only the parts of a pattern that are numbers.
    @Test
    void aPatternWithTheNameOfAMonthStopsTheGenerator() {
        var message = assertThrows(Unsupported.class, () -> generate("app:dateTimePattern \"yyyy-MM-dd HH:mm\"", "app:dateTimePattern \"d MMMM yyyy\"")).getMessage();
        assertTrue(message.contains("d MMMM yyyy"), message);
    }

    private static List<String> names(String file) {
        return Pattern.compile("\"name\" : \"(\\w+)\"").matcher(file).results().map(match -> match.group(1)).distinct().sorted().toList();
    }

    // The files of the fixture, with one text of its model replaced.
    private static Map<String, String> generate(String from, String to) {
        try {
            var text = Files.readString(FIXTURE.resolve("model.ttl"));
            assertTrue(text.contains(from), from);
            var model = ModelFactory.createDefaultModel().read(new StringReader(from.isEmpty() ? text : text.replace(from, to)), null, "TTL");
            return Generate.files(model.add(read(VOCABULARY)), read(Path.of("src/test/resources/fixture-mapping.ttl")),
                    read(FIXTURE.resolve("data.ttl")), read(FIXTURE.resolve("scenarios.ttl")), List.of("UC-1", "UC-2", "UC-3"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Model read(Path file) {
        return Rdf.read(List.of(file.toString()));
    }
}

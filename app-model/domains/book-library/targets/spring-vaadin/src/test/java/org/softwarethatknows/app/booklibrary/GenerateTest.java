package org.softwarethatknows.app.booklibrary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.Test;
import org.softwarethatknows.app.core.Knowledge;
import org.softwarethatknows.app.core.Scenarios;
import org.softwarethatknows.app.relational.Relational;
import org.softwarethatknows.app.springvaadin.Generate;
import org.softwarethatknows.app.springvaadin.ScenarioTestGenerator;

class GenerateTest {

    // The module runs in domains/book-library/targets/spring-vaadin.
    static final String VOCABULARY = "../../../../core/vocabulary/app.ttl";
    static final String MODEL = "../../model/book-library.ttl";

    // The same model gives the same files. Each load gives the blank nodes new ids, and Jena lists
    // statements in an order that depends on them: a generator that follows that order fails here.
    @Test
    void theSameModelGivesTheSameFiles() {
        var first = generate();
        for (int run = 0; run < 4; run++) assertEquals(first, generate(), "run " + (run + 2));
    }

    private static Map<String, String> generate() {
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, VOCABULARY);
        RDFDataMgr.read(model, MODEL);
        var mapping = ModelFactory.createDefaultModel();
        RDFDataMgr.read(mapping, "mapping.ttl");
        var useCases = List.of("UC-001", "UC-002", "UC-003");
        var files = new java.util.LinkedHashMap<>(Generate.files(model, mapping, useCases));
        var knowledge = Knowledge.load(Path.of(VOCABULARY), Path.of(MODEL));
        var data = ModelFactory.createDefaultModel();
        RDFDataMgr.read(data, "../../data/tutorial-data.ttl");
        var scenarios = ModelFactory.createDefaultModel();
        RDFDataMgr.read(scenarios, "../../model/scenarios.ttl");
        var generator = new ScenarioTestGenerator(knowledge, new Relational(knowledge.model(), mapping), data);
        files.put(generator.path(), generator.content(Scenarios.load(knowledge, scenarios), useCases));
        return files;
    }
}

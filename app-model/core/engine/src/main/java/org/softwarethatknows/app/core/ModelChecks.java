package org.softwarethatknows.app.core;

import java.util.ArrayList;
import java.util.List;
import org.apache.jena.query.QueryExecutionFactory;
import org.apache.jena.rdf.model.Model;

// Checks of a domain model itself, not of what it decides: each part names its source, every
// requirement is in the model or marked, every interpretation is used, every action can be reached
// from a view and a use case, every view and action names who may use it, every text for a person is in English. Each check is a query that
// selects the parts that break it.
public final class ModelChecks {

    public record Check(String name, String query) {}

    static final String PREFIXES = """
            PREFIX app:  <https://example.org/app#>
            PREFIX prov: <http://www.w3.org/ns/prov#>
            PREFIX rdf:  <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
            PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
            PREFIX sh:   <http://www.w3.org/ns/shacl#>
            """;

    public static final List<Check> ALL = List.of(
            new Check("everyPartNamesItsSource", """
                            SELECT ?part WHERE {
                              { ?part a ?kind . VALUES ?kind { app:Entity app:External app:Derived app:State app:Role
                                                               app:Action app:View app:Details app:UseCase app:Feature } }
                              UNION { ?shape sh:property ?part . ?part sh:name ?name }
                              UNION { ?shape sh:sparql ?part }
                              FILTER NOT EXISTS {
                                ?part prov:wasDerivedFrom ?source .
                                ?source a/rdfs:subClassOf* ?sourceKind . VALUES ?sourceKind { app:Source app:Interpretation app:OpenPoint }
                              }
                            }"""),
            new Check("everySourceIsQuotedAndEveryReferenceResolves", """
                            SELECT ?source WHERE {
                              { ?source a/rdfs:subClassOf* app:Source FILTER NOT EXISTS { ?source prov:value ?quote ; prov:wasQuotedFrom ?document } }
                              UNION { ?part prov:wasDerivedFrom ?source FILTER NOT EXISTS { ?source a ?kind } }
                            }"""),
            // Every requirement of the documents is in the model, or is marked, with a reason, as outside it
            // or as a requirement of a later release: nothing of the specification is lost without a trace.
            new Check("everyRequirementIsInTheModelOrMarkedOutsideItOrLater", """
                            SELECT ?requirement WHERE {
                              ?requirement a app:Requirement
                              FILTER NOT EXISTS { ?part prov:wasDerivedFrom ?requirement }
                              FILTER NOT EXISTS { ?requirement app:outsideTheModel|app:laterRelease ?reason }
                            }"""),
            new Check("aRequirementMarkedOutsideTheModelOrLaterIsNotUsedByIt", """
                            SELECT ?requirement WHERE {
                              ?requirement a app:Requirement ; app:outsideTheModel|app:laterRelease ?reason .
                              ?part prov:wasDerivedFrom ?requirement
                            }"""),
            new Check("everyInterpretationIsUsed", """
                            SELECT ?interpretation WHERE {
                              ?interpretation a app:Interpretation
                              FILTER NOT EXISTS { ?part prov:wasDerivedFrom ?interpretation }
                            }"""),
            new Check("everyActionIsOfferedInAViewAndBelongsToAUseCase", """
                            SELECT ?action WHERE {
                              ?action a app:Action .
                              FILTER (NOT EXISTS { ?view app:rowAction|app:viewAction ?action }
                                      || NOT EXISTS { { ?useCase app:action ?action } UNION { ?action app:laterRelease ?reason } })
                            }"""),
            new Check("anActionOnARowHasATargetAndAnActionOnAViewHasNone", """
                            SELECT ?action WHERE {
                              { ?view app:rowAction ?action FILTER NOT EXISTS { ?action app:target ?entity } }
                              UNION { ?view a app:View ; app:viewAction ?action . ?action app:target ?entity }
                              UNION { ?details a app:Details ; app:shows ?entity ; app:viewAction ?action
                                      FILTER NOT EXISTS { ?action app:target ?entity } }
                            }"""),
            new Check("everyViewAndActionNamesItsFeatureAndWhoMayUseIt", """
                            SELECT ?part WHERE {
                              ?part a ?kind . VALUES ?kind { app:View app:Details app:Action }
                              FILTER (NOT EXISTS { ?part app:actor ?role } || NOT EXISTS { ?part app:feature ?feature })
                            }"""),
            // A query and a text name a property without its entity.
            new Check("everyPropertyBelongsToOneEntity", """
                            SELECT ?property WHERE {
                              ?one sh:targetClass ?entity ; sh:property/sh:path ?property .
                              ?two sh:targetClass ?other ; sh:property/sh:path ?property .
                              FILTER (STR(?entity) < STR(?other))
                            }"""),
            new Check("everyViewHasATextForWhenItHasNoRow", """
                            SELECT ?view WHERE { ?view a app:View FILTER NOT EXISTS { ?view app:emptyText ?text } }"""),
            new Check("everyTextForAPersonIsInEnglish", """
                            SELECT ?part WHERE {
                              { ?part a ?kind . VALUES ?kind { app:Entity app:Role app:Action app:View app:Details app:UseCase app:State } }
                              FILTER NOT EXISTS { ?part rdfs:label ?label FILTER (lang(?label) = "en") }
                            }""")
            );

    private ModelChecks() {}

    // The parts of the model that break the check.
    public static List<String> violations(Model model, Check check) {
        var result = new ArrayList<String>();
        try (var execution = QueryExecutionFactory.create(PREFIXES + check.query(), model)) {
            execution.execSelect().forEachRemaining(row -> result.add(row.get(row.varNames().next()).toString()));
        }
        return result;
    }
}

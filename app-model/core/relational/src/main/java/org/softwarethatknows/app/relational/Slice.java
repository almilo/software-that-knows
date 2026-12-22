package org.softwarethatknows.app.relational;

import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.string;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;

// The part of an application that some use cases need: their actions and their views.
public record Slice(List<Resource> actions, List<Resource> views, List<Resource> useCases) {

    public static Slice of(Model model, List<String> useCaseIds) {
        var useCases = subjects(model, RDF.type, USE_CASE).sorted(Comparator.comparing(useCase -> string(useCase, ID))).toList();
        var chosen = useCases.stream().filter(useCase -> useCaseIds.contains(string(useCase, ID))).toList();
        var actions = chosen.stream().flatMap(useCase -> resources(useCase, USE_CASE_ACTION).stream()).distinct().toList();
        // A view of an action can be in another use case than the action.
        var views = Stream.concat(chosen.stream().flatMap(useCase -> resources(useCase, USE_CASE_VIEW).stream()),
                actions.stream().flatMap(action -> subjects(model, ROW_ACTION, action)).filter(view -> view.hasProperty(RDF.type, VIEW))).distinct().toList();
        return new Slice(actions, views, useCases);
    }

    // The place of a view in the menu: that of its use case, or after all of them.
    public int menuOrder(Resource view) {
        var first = useCases.stream().filter(useCase -> useCase.hasProperty(USE_CASE_VIEW, view)).findFirst();
        return first.map(useCases::indexOf).orElse(useCases.size()) + 1;
    }
}

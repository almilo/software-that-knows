package org.softwarethatknows.app.review;

import static org.softwarethatknows.app.core.Rdf.label;
import static org.softwarethatknows.app.core.Rdf.resources;
import static org.softwarethatknows.app.core.Rdf.subjects;
import static org.softwarethatknows.app.core.Vocabulary.*;
import static org.softwarethatknows.app.review.English.lower;
import static org.softwarethatknows.app.review.English.series;
import static org.softwarethatknows.app.review.Html.esc;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.softwarethatknows.app.core.Rdf;

// The names of the parts of a model, as the generated text writes them.
final class Names {

    private final Model model;

    Names(Model model) {
        this.model = model;
    }

    // The application has accounts, and each part is only for some of them.
    boolean signIn() {
        return model.contains(null, ACCOUNT_CLASS);
    }

    // "«Name»": the name of a property as the text writes it.
    String quoted(Resource property) {
        return quoted(Rdf.propertyName(model, property));
    }

    static String quoted(String name) {
        return "«" + esc(name) + "»";
    }

    // "name" for a property; "name of the holder" for a sequence path.
    String path(List<? extends Resource> steps) {
        if (steps.size() == 1) return Rdf.propertyName(model, steps.getFirst());
        var names = new ArrayList<String>();
        for (var step : steps) names.addFirst("the " + lower(Rdf.propertyName(model, step)));
        return String.join(" of ", names).substring("the ".length());
    }

    String noun(Resource entity) {
        return lower(label(entity));
    }

    // "open hold": what is in a state.
    String inState(Resource state) {
        return lower(label(state)) + " " + noun(state.getPropertyResourceValue(STATE_OF));
    }

    String roles(List<Resource> roles) {
        return series(roles.stream().map(role -> quoted(label(role))).toList(), "or");
    }

    List<Resource> shapes(Resource property) {
        return subjects(model, SH_PATH, property).toList();
    }

    // The entity of a property shape.
    Optional<Resource> entityOfShape(Resource propertyShape) {
        return subjects(model, SH_PROPERTY, propertyShape).flatMap(shape -> resources(shape, SH_TARGET_CLASS).stream()).findFirst();
    }

    Optional<Resource> entityOf(Resource property) {
        return shapes(property).stream().map(this::entityOfShape).flatMap(Optional::stream).findFirst();
    }

    // The local name of the datatype at the end of a path: "string", "dateTime".
    String datatype(List<? extends Resource> steps) {
        return Rdf.datatype(model, steps.getLast()).map(type -> type.substring(type.indexOf('#') + 1)).orElse("");
    }
}

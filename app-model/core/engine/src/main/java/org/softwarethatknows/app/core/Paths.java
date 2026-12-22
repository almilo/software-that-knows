package org.softwarethatknows.app.core;

import java.util.stream.Collectors;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;

// A SHACL path (a property, or a list of properties: a sequence path) as a SPARQL property path.
final class Paths {

    private Paths() {}

    static String sparql(RDFNode path) {
        if (path.isURIResource()) return "<" + path.asResource().getURI() + ">";
        if (path.canAs(RDFList.class)) {
            return path.as(RDFList.class).asJavaList().stream()
                    .map(Paths::sparql)
                    .collect(Collectors.joining("/"));
        }
        throw new IllegalArgumentException("Only properties and sequence paths are supported: " + path);
    }
}

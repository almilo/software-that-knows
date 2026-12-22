package org.softwarethatknows.app.core;

import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;

// The terms of the application vocabulary (core/vocabulary/app.ttl) and of SHACL that the engine reads.
public final class Vocabulary {

    public static final String APP = "https://example.org/app#";
    public static final String SH = "http://www.w3.org/ns/shacl#";

    public static final Resource STATE = resource(APP, "State");
    public static final Resource ACTION = resource(APP, "Action");
    public static final Resource VIEW = resource(APP, "View");

    public static final Property ACCOUNT_CLASS = property(APP, "accountClass");
    public static final Property ROLE_PROPERTY = property(APP, "roleProperty");
    public static final Property STATE_OF = property(APP, "stateOf");
    public static final Property CONDITION = property(APP, "condition");
    public static final Property IN = property(APP, "state");
    public static final Property READABLE_BY = property(APP, "readableBy");
    public static final Property ROLE = property(APP, "role");
    public static final Property WHEN = property(APP, "when");
    public static final Property ACTOR = property(APP, "actor");
    public static final Property TARGET = property(APP, "target");
    public static final Property INPUT = property(APP, "input");
    public static final Property CREATES = property(APP, "creates");
    public static final Property VARIABLE = property(APP, "variable");
    public static final Property CLASS = property(APP, "class");
    public static final Property REFUSED_WHEN = property(APP, "refusedWhen");
    public static final Property PRECONDITION = property(APP, "precondition");
    public static final Property CONFIRMATION = property(APP, "confirmation");
    public static final Property IGNORE_CASE = property(APP, "ignoreCase");
    public static final Property COLLATION = property(APP, "collation");
    public static final Resource UNICODE_ROOT = ResourceFactory.createResource(APP + "unicodeRoot");
    public static final Property NO_MATCH_TEXT = property(APP, "noMatchText");
    public static final Property SH_SELECT = property(SH, "select");
    public static final Property FINDING = property(APP, "finding");
    public static final Property EFFECT = property(APP, "effect");
    public static final Property SHOWS = property(APP, "shows");
    public static final Property IN_STATE = property(APP, "inState");
    public static final Property COLUMN = property(APP, "column");
    public static final Property SEARCH_ON = property(APP, "searchOn");
    public static final Property ORDER_BY = property(APP, "orderBy");
    public static final Property DESCENDING = property(APP, "descending");
    public static final Property EMPTY_TEXT = property(APP, "emptyText");
    public static final Property ROW_ACTION = property(APP, "rowAction");
    public static final Property VIEW_ACTION = property(APP, "viewAction");

    public static final Property SH_ASK = property(SH, "ask");
    public static final Property SH_CONSTRUCT = property(SH, "construct");
    public static final Property SH_RULE = property(SH, "rule");
    public static final Property SH_ORDER = property(SH, "order");
    public static final Property SH_TARGET_CLASS = property(SH, "targetClass");
    public static final Property SH_PATH = property(SH, "path");
    public static final Property SH_NAME = property(SH, "name");
    public static final Property SH_DATATYPE = property(SH, "datatype");
    public static final Property SH_PREFIXES = property(SH, "prefixes");
    public static final Property SH_DECLARE = property(SH, "declare");
    public static final Property SH_PREFIX = property(SH, "prefix");
    public static final Property SH_NAMESPACE = property(SH, "namespace");

    private Vocabulary() {}

    private static Resource resource(String namespace, String name) {
        return ResourceFactory.createResource(namespace + name);
    }

    private static Property property(String namespace, String name) {
        return ResourceFactory.createProperty(namespace, name);
    }
}

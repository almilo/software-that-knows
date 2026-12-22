package org.softwarethatknows.app.core;

import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;

// The terms that the core and the stacks read: the application vocabulary (core/vocabulary/app.ttl),
// SHACL (SH_...) and PROV. Each term is here once; the classes import them (import static).
public final class Vocabulary {

    public static final String APP = "https://example.org/app#";
    public static final String SH = "http://www.w3.org/ns/shacl#";
    public static final String PROV = "http://www.w3.org/ns/prov#";

    // The classes of app:
    public static final Resource ENTITY = resource("Entity");
    public static final Resource EXTERNAL = resource("External");
    public static final Resource DERIVED = resource("Derived");
    public static final Resource STATE = resource("State");
    public static final Resource ROLE_CLASS = resource("Role");
    public static final Resource SECRET = resource("Secret");
    public static final Resource ACTION = resource("Action");
    public static final Resource VIEW = resource("View");
    public static final Resource USE_CASE = resource("UseCase");
    public static final Resource SOURCE = resource("Source");
    public static final Resource GLOSSARY = resource("Glossary");
    public static final Resource REQUIREMENT = resource("Requirement");
    public static final Resource ASSUMPTION = resource("Assumption");
    public static final Resource INTERPRETATION = resource("Interpretation");
    public static final Resource STACK_DECISION = resource("StackDecision");
    public static final Resource OPEN_POINT = resource("OpenPoint");
    public static final Resource UNICODE_ROOT = resource("unicodeRoot");
    public static final Resource DETAILS = resource("Details");
    public static final Resource TODAY = resource("today");
    public static final Resource STARTS_WITH = resource("startsWith");

    // The model as a whole
    public static final Property ACCOUNT_CLASS = app("accountClass");
    public static final Property ROLE_PROPERTY = app("roleProperty");
    public static final Property COLLATION = app("collation");
    public static final Property DATE_TIME_PATTERN = app("dateTimePattern");
    public static final Property DATE_PATTERN = app("datePattern");

    // Entities, states, roles
    public static final Property UNIQUE = app("unique");
    public static final Property UNIQUE_WITHIN = app("uniqueWithin");
    public static final Property TRIMMED = app("trimmed");
    public static final Property NOT_AFTER = app("notAfter");
    public static final Property DISPLAYED_BY = app("displayedBy");
    public static final Property NOT_FOUND_TEXT = app("notFoundText");
    public static final Property STATE_OF = app("stateOf");
    public static final Property CONDITION = app("condition");
    public static final Property IN = app("state");
    public static final Property CODE = app("code");
    public static final Property READABLE_BY = app("readableBy");
    public static final Property ROLE = app("role");
    public static final Property WHEN = app("when");

    // Actions; an action and a view have a feature, actors and a state
    public static final Property FEATURE = app("feature");
    public static final Property ACTOR = app("actor");
    public static final Property IN_STATE = app("inState");
    public static final Property TARGET = app("target");
    public static final Property PRECONDITION = app("precondition");
    public static final Property INPUT = app("input");
    public static final Property CREATES = app("creates");
    public static final Property VARIABLE = app("variable");
    public static final Property CLASS = app("class");
    public static final Property EFFECT = app("effect");
    public static final Property CONFIRMATION = app("confirmation");
    public static final Property UNDER = app("under");
    public static final Property SUBMIT_TEXT = app("submitText");
    public static final Property REFUSED_TEXT = app("refusedText");
    public static final Property NEXT = app("next");
    public static final Property CANCEL = app("cancel");

    // Views
    public static final Property SHOWS = app("shows");
    public static final Property COLUMN = app("column");
    public static final Property SEARCH_ON = app("searchOn");
    public static final Property ORDER_BY = app("orderBy");
    public static final Property DESCENDING = app("descending");
    public static final Property IGNORE_CASE = app("ignoreCase");
    public static final Property EMPTY_TEXT = app("emptyText");
    public static final Property NO_MATCH_TEXT = app("noMatchText");
    public static final Property ROW_ACTION = app("rowAction");
    public static final Property VIEW_ACTION = app("viewAction");
    public static final Property SEARCH_MATCH = app("searchMatch");
    public static final Property SEARCH_LABEL = app("searchLabel");
    public static final Property SEARCH_TEXT = app("searchText");
    public static final Property OPENS = app("opens");
    public static final Property ONLY_MATCH_OPENS = app("onlyMatchOpens");
    public static final Property JOINED_BY = app("joinedBy");
    public static final Property RECORDED = app("recorded");
    public static final Property PART = app("part");
    public static final Property THROUGH = app("through");

    // Use cases, requirements, interpretations
    public static final Property ID = app("id");
    public static final Property USE_CASE_VIEW = app("view");
    public static final Property USE_CASE_ACTION = app("action");
    public static final Property ALTERNATIVE = app("alternative");
    public static final Property LATER_RELEASE = app("laterRelease");
    public static final Property ABOUT = app("about");
    public static final Property ANSWER = app("answer");
    public static final Property BY = app("by");
    public static final Property ON = app("on");
    public static final Property SEEN = app("seen");
    public static final Property REPLY = app("reply");

    public static final Property WAS_DERIVED_FROM = property(PROV, "wasDerivedFrom");
    public static final Property WAS_QUOTED_FROM = property(PROV, "wasQuotedFrom");
    public static final Property AT_LOCATION = property(PROV, "atLocation");
    public static final Property VALUE = property(PROV, "value");

    public static final Property SH_TARGET_CLASS = sh("targetClass");
    public static final Property SH_PROPERTY = sh("property");
    public static final Property SH_PATH = sh("path");
    public static final Property SH_NAME = sh("name");
    public static final Property SH_DESCRIPTION = sh("description");
    public static final Property SH_ORDER = sh("order");
    public static final Property SH_DATATYPE = sh("datatype");
    public static final Property SH_CLASS = sh("class");
    public static final Property SH_IN = sh("in");
    public static final Property SH_INVERSE_PATH = sh("inversePath");
    public static final Property SH_DEFAULT_VALUE = sh("defaultValue");
    public static final Property SH_MIN_COUNT = sh("minCount");
    public static final Property SH_MAX_COUNT = sh("maxCount");
    public static final Property SH_MIN_LENGTH = sh("minLength");
    public static final Property SH_MAX_LENGTH = sh("maxLength");
    public static final Property SH_MIN_INCLUSIVE = sh("minInclusive");
    public static final Property SH_MAX_INCLUSIVE = sh("maxInclusive");
    public static final Property SH_PATTERN = sh("pattern");
    public static final Property SH_MESSAGE = sh("message");
    public static final Property SH_SPARQL = sh("sparql");
    public static final Property SH_RULE = sh("rule");
    public static final Property SH_ASK = sh("ask");
    public static final Property SH_SELECT = sh("select");
    public static final Property SH_CONSTRUCT = sh("construct");
    public static final Property SH_PREFIXES = sh("prefixes");
    public static final Property SH_DECLARE = sh("declare");
    public static final Property SH_PREFIX = sh("prefix");
    public static final Property SH_NAMESPACE = sh("namespace");

    private Vocabulary() {}

    private static Resource resource(String name) {
        return ResourceFactory.createResource(APP + name);
    }

    private static Property app(String name) {
        return property(APP, name);
    }

    private static Property sh(String name) {
        return property(SH, name);
    }

    private static Property property(String namespace, String name) {
        return ResourceFactory.createProperty(namespace, name);
    }
}

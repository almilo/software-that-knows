// Oxigraph: an RDF store with a SPARQL 1.1 engine, compiled to WebAssembly. The rest of the app reads RDF only
// through this file. "oxigraph" resolves to its browser build in the app (load it first: init.ts) and to its
// Node build in the tests, which loads itself.
import { Store, namedNode, type Term } from "oxigraph";

export type { Term };

export const RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
export const RDFS = "http://www.w3.org/2000/01/rdf-schema#";
export const XSD = "http://www.w3.org/2001/XMLSchema#";
export const SH = "http://www.w3.org/ns/shacl#";
export const PROV = "http://www.w3.org/ns/prov#";

const PREFIXES = Object.entries({ rdf: RDF, rdfs: RDFS, xsd: XSD, sh: SH, prov: PROV })
  .map(([prefix, namespace]) => `PREFIX ${prefix}: <${namespace}>\n`)
  .join("");

// A parsed model. Blank nodes cannot be named in SPARQL, so a reader walks the graph with objects() and subjects().
export type Graph = {
  objects: (subject: Term, predicate: string) => Term[];
  subjects: (predicate: string, object: string) => Term[];
  list: (head: Term) => Term[];
  select: (query: string) => Record<string, Term>[];
};

// Parses Turtle into a graph to query. Throws the parser's message, with the line and column, on a syntax error.
export function parseTurtle(turtle: string) {
  const store = new Store();
  store.load(turtle, { format: "text/turtle", base_iri: "https://example.org/" });
  return {
    objects: (subject, predicate) => objects(store, subject, predicate),
    subjects: (predicate, object) => store.match(null, namedNode(predicate), namedNode(object)).map((q) => q.subject),
    list: (head) => list(store, head),
    select: (query) => select(store, query),
  } satisfies Graph;
}

// https://example.org/domain#birthDate → birthDate
export function localName(term: Term | string) {
  return (typeof term === "string" ? term : term.value).replace(/^.*[#/]/, "");
}

// The text of a literal in English, else without a language, else in any language.
export function englishText(literals: Term[]) {
  const ranked = [...literals].sort((a, b) => rank(a) - rank(b));
  return ranked[0]?.value;
}

function select(store: Store, query: string) {
  const rows = store.query(PREFIXES + query);
  if (!isSolutions(rows)) throw new Error(`Not a SELECT query: ${query}`);
  return rows.map((row): Record<string, Term> => Object.fromEntries(row));
}

// A SELECT query gives solutions, each a map from variable to term. The other forms give quads, a boolean or text.
function isSolutions(result: ReturnType<Store["query"]>): result is Map<string, Term>[] {
  return Array.isArray(result) && result.every((row) => !("termType" in row));
}

// An RDF list ( a b c ) is a chain of rdf:first and rdf:rest nodes that ends with rdf:nil. SPARQL cannot read it
// in order, so this walks it.
function list(store: Store, head: Term): Term[] {
  if (head.value === `${RDF}nil`) return [];
  const [first] = objects(store, head, `${RDF}first`);
  const [rest] = objects(store, head, `${RDF}rest`);
  return first && rest ? [first, ...list(store, rest)] : [];
}

function objects(store: Store, subject: Term, predicate: string) {
  return store.match(subject as Parameters<Store["match"]>[0], namedNode(predicate), null).map((q) => q.object);
}

function rank(literal: Term) {
  if (literal.termType !== "Literal") return 3;
  if (literal.language === "en") return 0;
  return literal.language === "" ? 1 : 2;
}

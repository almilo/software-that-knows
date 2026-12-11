// Reads the form of a model from its SHACL shapes. The form is the sh:NodeShape with a sh:targetClass; its fields
// are its sh:property shapes. What it does not understand it reports as a problem and works around, so that a
// learner who edits the model always sees a form.
import { PROV, RDF, RDFS, SH, XSD, englishText, localName, parseTurtle, type Graph, type Term } from "../rdf/rdf";
import type { Choice, Field, FieldType, Form, FormReading, Group } from "./form";

export function readForm(turtle: string): FormReading {
  try {
    return readGraph(parseTurtle(turtle));
  } catch (error) {
    return { status: "unreadable", message: error instanceof Error ? error.message : String(error) };
  }
}

function readGraph(graph: Graph): FormReading {
  const [shape, ...others] = graph
    .subjects(`${RDF}type`, `${SH}NodeShape`)
    .filter((s) => graph.objects(s, `${SH}targetClass`).length > 0)
    .sort((a, b) => a.value.localeCompare(b.value));
  if (!shape) {
    return { status: "unreadable", message: "The model has no sh:NodeShape with a sh:targetClass: there is no form." };
  }
  const problems = others.map((s) => `The model has more than one form: ${localName(s)} is not shown.`);
  const read = graph.objects(shape, `${SH}property`).map((node) => readField(graph, node));
  const placed = read.flatMap((r) => r.placed ?? []).sort(byPosition);
  const groups = uniqueGroups(placed.map((p) => p.position.group));

  return {
    status: "read",
    form: {
      title: text(graph, shape, `${RDFS}label`) ?? localName(shape),
      ...optional("description", text(graph, shape, `${RDFS}comment`)),
      groups: groups.map(({ key, label }) => ({ key, label })),
      fields: placed.map((p) => p.field),
      problems: [...problems, ...read.flatMap((r) => r.problems)],
    } satisfies Form,
  };
}

type Position = { group?: Group & { order: number }; order: number };
type Placed = { field: Field; position: Position };
type ReadField = { placed?: Placed; problems: string[] };

function readField(graph: Graph, node: Term): ReadField {
  const [path] = graph.objects(node, `${SH}path`);
  if (!path || path.termType !== "NamedNode") {
    return { problems: ["A sh:property shape has no sh:path to a property: it is not shown."] };
  }
  const key = localName(path);
  const label = text(graph, node, `${SH}name`) ?? key;
  const { type, problems } = fieldType(graph, node, label);
  const group = readGroup(graph, node);
  const field = {
    key,
    path: path.value,
    label,
    ...optional("description", text(graph, node, `${SH}description`)),
    ...optional("group", group?.key),
    type,
    required: (number(graph, node, `${SH}minCount`) ?? 0) >= 1,
    sources: graph
      .objects(node, `${PROV}wasDerivedFrom`)
      .map((source) => text(graph, source, `${RDFS}label`) ?? localName(source))
      .sort(byNumber),
  } satisfies Field;
  const position = { ...optional("group", group), order: number(graph, node, `${SH}order`) ?? Infinity };
  return { placed: { field, position }, problems };
}

function fieldType(graph: Graph, node: Term, label: string) {
  const [choices] = graph.objects(node, `${SH}in`);
  if (choices) {
    const members = graph.list(choices).map((choice): Choice => ({
      key: localName(choice),
      label: text(graph, choice, `${RDFS}label`) ?? localName(choice),
    }));
    return { type: { kind: "choice", choices: members } satisfies FieldType, problems: [] };
  }
  const datatype = graph.objects(node, `${SH}datatype`)[0]?.value ?? `${XSD}string`;
  const range = {
    ...optional("minimum", number(graph, node, `${SH}minInclusive`)),
    ...optional("maximum", number(graph, node, `${SH}maxInclusive`)),
  };
  const kinds: Record<string, FieldType> = {
    [`${XSD}string`]: {
      kind: "text",
      ...optional("minLength", number(graph, node, `${SH}minLength`)),
      ...optional("maxLength", number(graph, node, `${SH}maxLength`)),
      ...optional("pattern", graph.objects(node, `${SH}pattern`)[0]?.value),
    },
    [`${XSD}date`]: { kind: "date" },
    [`${XSD}integer`]: { kind: "integer", ...range },
    [`${XSD}decimal`]: { kind: "decimal", ...range },
    [`${XSD}double`]: { kind: "decimal", ...range },
    [`${XSD}boolean`]: { kind: "boolean" },
  };
  const type = kinds[datatype];
  if (type) return { type, problems: [] };
  const name = datatype.startsWith(XSD) ? `xsd:${localName(datatype)}` : `<${datatype}>`;
  return {
    type: { kind: "text" } satisfies FieldType,
    problems: [`${label}: the form does not know the datatype ${name}, and shows a text field.`],
  };
}

function readGroup(graph: Graph, node: Term) {
  const [group] = graph.objects(node, `${SH}group`);
  if (!group) return undefined;
  const key = localName(group);
  return {
    key,
    label: text(graph, group, `${RDFS}label`) ?? key,
    order: number(graph, group, `${SH}order`) ?? Infinity,
  };
}

function uniqueGroups(groups: (Position["group"] | undefined)[]) {
  return groups.flatMap((g) => g ?? []).filter((g, index, all) => all.findIndex((o) => o.key === g.key) === index);
}

// RDF keeps no order: fields without a sh:group come first, then by group, by sh:order, and by key.
function byPosition(a: Placed, b: Placed) {
  return (
    compareOrder(a.position.group?.order ?? -Infinity, b.position.group?.order ?? -Infinity) ||
    compareOrder(a.position.order, b.position.order) ||
    a.field.key.localeCompare(b.field.key)
  );
}

function compareOrder(a: number, b: number) {
  return a === b ? 0 : a < b ? -1 : 1;
}

function text(graph: Graph, subject: Term, predicate: string) {
  return englishText(graph.objects(subject, predicate));
}

function number(graph: Graph, subject: Term, predicate: string) {
  const [value] = graph.objects(subject, predicate);
  return value ? Number(value.value) : undefined;
}

// Adds a property only when it has a value: the form has no properties set to undefined.
function optional<K extends string, V>(key: K, value: V | undefined) {
  const property: Partial<Record<K, V>> = {};
  if (value !== undefined) property[key] = value;
  return property;
}

// Numbers in labels sort as numbers: "Art. 5" before "Art. 10".
const byNumber = new Intl.Collator("en", { numeric: true }).compare;

// The form for JSON Forms (https://jsonforms.io): a JSON Schema for the answers, and a UI schema that lays the
// fields out. The renderer knows nothing of the model; the model knows nothing of the renderer.
import type { Field, FieldType, Form } from "../form/form";

export type Answers = Record<string, unknown>;
export type Schema = { type: "object"; properties: Record<string, PropertySchema>; required?: string[] };
export type UiSchema = { type: string; scope?: string; label?: string; elements?: UiSchema[] };
type PropertySchema = { type: string; oneOf?: { const: string; title: string }[]; [keyword: string]: unknown };

export type JsonFormsSchemas = { schema: Schema; uischema: UiSchema };

export function toJsonForms(form: Form): JsonFormsSchemas {
  const required = form.fields.filter((f) => f.required).map((f) => f.key);
  const schema: Schema = {
    type: "object",
    properties: Object.fromEntries(form.fields.map((f) => [f.key, property(f)])),
    ...(required.length > 0 && { required }),
  };
  const ungrouped = form.fields.filter((f) => f.group === undefined).map(control);
  const groups = form.groups.map((group): UiSchema => ({
    type: "Group",
    label: group.label,
    elements: form.fields.filter((f) => f.group === group.key).map(control),
  }));
  const uischema: UiSchema = { type: "VerticalLayout", elements: [...ungrouped, ...groups] };
  return { schema, uischema };
}

// The field of a control that JSON Forms rendered. A control's element has an id made from its scope,
// "#/properties/birthDate", with a number added when the same id is in use already ("#/properties/birthDate2").
export function fieldOfControl(id: string, keys: string[]) {
  const exact = keys.find((key) => id === scopeOf(key));
  return exact ?? keys.find((key) => new RegExp(`^${escape(scopeOf(key))}\\d+$`).test(id));
}

// The errors of the answers that the form shows: those of the fields with an answer, as the learner types, and the
// missing answers only once the learner asks to check them.
export function shownErrors<E extends { keyword: string; instancePath: string }>(
  errors: E[],
  answers: Answers,
  checkMissing: boolean,
) {
  return errors.filter((error) =>
    error.keyword === "required" ? checkMissing : error.instancePath.slice(1) in answers,
  );
}

// JSON Forms hands the answers back untyped: they are an object of answers by key, or nothing yet.
export function isAnswers(data: unknown): data is Answers {
  return typeof data === "object" && data !== null && !Array.isArray(data);
}

// When the model changes, the answers that no longer fit their field go: a text in a field that became a
// checkbox, or the answer to a field that is gone.
export function keepAnswers(answers: Answers, schema: Schema) {
  return Object.fromEntries(
    Object.entries(answers).filter(([key, value]) => {
      const property = schema.properties[key];
      return property !== undefined && fits(value, property);
    }),
  );
}

function property(field: Field): PropertySchema {
  return {
    ...typeSchema(field.type),
    title: field.label,
    ...(field.description !== undefined && { description: field.description }),
  };
}

function typeSchema(type: FieldType): PropertySchema {
  switch (type.kind) {
    case "text": {
      const { kind: _, ...limits } = type;
      return { type: "string", ...limits };
    }
    case "date":
      return { type: "string", format: "date" };
    case "integer": {
      const { kind: _, ...limits } = type;
      return { type: "integer", ...limits };
    }
    case "decimal": {
      const { kind: _, ...limits } = type;
      return { type: "number", ...limits };
    }
    case "boolean":
      return { type: "boolean" };
    case "choice":
      return { type: "string", oneOf: type.choices.map((c) => ({ const: c.key, title: c.label })) };
  }
}

function scopeOf(key: string) {
  return `#/properties/${key}`;
}

function control(field: Field): UiSchema {
  return { type: "Control", scope: scopeOf(field.key) };
}

function fits(value: unknown, property: PropertySchema) {
  const { oneOf } = property;
  if (oneOf) return oneOf.some((choice) => choice.const === value);
  if (property.type === "integer") return Number.isInteger(value);
  if (property.type === "number") return typeof value === "number";
  return typeof value === property.type;
}

function escape(text: string) {
  return text.replaceAll(/[.*+?^${}()|[\]\\]/g, String.raw`\$&`);
}

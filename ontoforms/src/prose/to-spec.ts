// Writes a form back as an ordinance: the reverse of what Claude did when it wrote the model from the spec. A
// program writes it, from the form alone, so every article has the same shape:
//   (1) what the form asks, linked to the field
//   (2) whether the answer is required, and what it is: its type and its limits, or its choices
//   (3) the help text, when the field has one
//   and the source of the field, when it has one.
// The fields without a group come first; each group is a chapter. The articles are numbered across chapters.
import type { Block, Document, Inline } from "../document/document";
import type { Field, FieldType, Form } from "../form/form";

export function toSpec(form: Form): Document {
  const ungrouped = form.fields.filter((f) => f.group === undefined);
  const chapters = form.groups.map((group, index) => ({
    heading: `Chapter ${index + 1}: ${group.label}`,
    fields: form.fields.filter((f) => f.group === group.key),
  }));
  const intro: Block[] = [
    heading(1, form.title),
    ...(form.description === undefined ? [] : [paragraph(form.description)]),
  ];
  const articles = ungrouped.flatMap((f, index) => article(f, index + 1, 2));
  const grouped = chapters.reduce<{ blocks: Block[]; next: number }>(
    ({ blocks, next }, chapter) => ({
      blocks: [
        ...blocks,
        heading(2, chapter.heading),
        ...chapter.fields.flatMap((f, index) => article(f, next + index, 3)),
      ],
      next: next + chapter.fields.length,
    }),
    { blocks: [], next: ungrouped.length + 1 },
  );
  return [...intro, ...articles, ...grouped.blocks];
}

function article(field: Field, number: number, level: 2 | 3): Block[] {
  const asks: Inline[] = field.label.endsWith("?")
    ? [text("(1) The form asks: "), link(field)]
    : [text("(1) The form asks for "), link(field), text(".")];
  const required = `(2) The answer is ${field.required ? "required" : "optional"}`;
  return [
    heading(level, `Art. ${number} ${field.label}`),
    { kind: "paragraph", content: asks },
    ...answer(field.type, required),
    ...(field.description === undefined ? [] : [paragraph(`(3) The form explains: “${field.description}”`)]),
    ...(field.sources.length === 0 ? [] : [paragraph(`Source: ${field.sources.join(", ")}.`)]),
  ];
}

function answer(type: FieldType, required: string): Block[] {
  if (type.kind !== "choice") return [paragraph(`${required}: ${kind(type)}.`)];
  const items = type.choices.map((choice, index, all) => [
    text(`${choice.label}${index === all.length - 1 ? "." : ";"}`),
  ]);
  return [paragraph(`${required}: one of`), { kind: "list", ordered: false, items }];
}

function kind(type: Exclude<FieldType, { kind: "choice" }>) {
  switch (type.kind) {
    case "text": {
      const length = range(type.minLength, type.maxLength, " characters");
      const pattern = type.pattern === undefined ? "" : `, that matches the pattern ${type.pattern}`;
      return `a text${length}${pattern}`;
    }
    case "date":
      return "a date";
    case "integer":
      return `a whole number${range(type.minimum, type.maximum, "")}`;
    case "decimal":
      return `a number${range(type.minimum, type.maximum, "")}`;
    case "boolean":
      return "yes or no";
  }
}

// " from 0 to 600", " of at least 18", " of at most 40 characters"
function range(minimum: number | undefined, maximum: number | undefined, unit: string) {
  if (minimum !== undefined && maximum !== undefined) {
    return unit === "" ? ` from ${minimum} to ${maximum}` : ` of ${minimum} to ${maximum}${unit}`;
  }
  if (minimum !== undefined) return ` of at least ${minimum}${unit}`;
  if (maximum !== undefined) return ` of at most ${maximum}${unit}`;
  return "";
}

function heading(level: 1 | 2 | 3, content: string): Block {
  return { kind: "heading", level, content: [text(content)] };
}

function paragraph(content: string): Block {
  return { kind: "paragraph", content: [text(content)] };
}

function text(content: string): Inline {
  return { kind: "text", text: content };
}

function link(field: Field): Inline {
  return { kind: "field", field: field.key, text: field.label };
}

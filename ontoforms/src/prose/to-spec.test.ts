import { describe, expect, test } from "vite-plus/test";
import type { Field, Form } from "../form/form";
import { toSpec } from "./to-spec";

describe("toSpec()", () => {
  test("writes an article for each field: what the form asks, the answer and where the field comes from", () => {
    const spec = toSpec(
      form([
        field("name", "Full name", { kind: "text", maxLength: 40 }, { required: true, sources: ["Art. 2 para. 1"] }),
        field(
          "parent",
          "Are you the mother or the other parent?",
          {
            kind: "choice",
            choices: [
              { key: "mother", label: "The mother" },
              { key: "other", label: "The other parent" },
            ],
          },
          { description: "The father, or the mother's wife." },
        ),
      ]),
    );

    expect(spec).toEqual([
      { kind: "heading", level: 1, content: [{ kind: "text", text: "Application" }] },
      { kind: "paragraph", content: [{ kind: "text", text: "What a person declares." }] },
      { kind: "heading", level: 2, content: [{ kind: "text", text: "Art. 1 Full name" }] },
      {
        kind: "paragraph",
        content: [
          { kind: "text", text: "(1) The form asks for " },
          { kind: "field", field: "name", text: "Full name" },
          { kind: "text", text: "." },
        ],
      },
      {
        kind: "paragraph",
        content: [{ kind: "text", text: "(2) The answer is required: a text of at most 40 characters." }],
      },
      { kind: "paragraph", content: [{ kind: "text", text: "Source: Art. 2 para. 1." }] },
      {
        kind: "heading",
        level: 2,
        content: [{ kind: "text", text: "Art. 2 Are you the mother or the other parent?" }],
      },
      {
        kind: "paragraph",
        content: [
          { kind: "text", text: "(1) The form asks: " },
          { kind: "field", field: "parent", text: "Are you the mother or the other parent?" },
        ],
      },
      { kind: "paragraph", content: [{ kind: "text", text: "(2) The answer is optional: one of" }] },
      {
        kind: "list",
        ordered: false,
        items: [[{ kind: "text", text: "The mother;" }], [{ kind: "text", text: "The other parent." }]],
      },
      {
        kind: "paragraph",
        content: [{ kind: "text", text: "(3) The form explains: “The father, or the mother's wife.”" }],
      },
    ]);
  });

  test("describes each type and its limits", () => {
    const answers = [
      { kind: "text" },
      { kind: "text", minLength: 15, maxLength: 34, pattern: "^[A-Z]{2}" },
      { kind: "date" },
      { kind: "integer", minimum: 0, maximum: 600 },
      { kind: "integer", minimum: 18 },
      { kind: "decimal", maximum: 1000.5 },
      { kind: "boolean" },
    ] as const;
    const spec = toSpec(form(answers.map((type, index) => field(`f${index}`, `Field ${index}`, type))));
    const sentences = spec.flatMap((block) =>
      block.kind === "paragraph" && block.content[0]?.kind === "text" && block.content[0].text.startsWith("(2)")
        ? [block.content[0].text]
        : [],
    );

    expect(sentences).toEqual([
      "(2) The answer is optional: a text.",
      "(2) The answer is optional: a text of 15 to 34 characters, that matches the pattern ^[A-Z]{2}.",
      "(2) The answer is optional: a date.",
      "(2) The answer is optional: a whole number from 0 to 600.",
      "(2) The answer is optional: a whole number of at least 18.",
      "(2) The answer is optional: a number of at most 1000.5.",
      "(2) The answer is optional: yes or no.",
    ]);
  });

  test("puts the fields of each group in a chapter, after the fields without a group", () => {
    const spec = toSpec({
      ...form([field("a", "A", { kind: "text" }), field("b", "B", { kind: "text" }, { group: "you" })]),
      groups: [{ key: "you", label: "You" }],
    });
    const headings = spec.flatMap((block) =>
      block.kind === "heading" ? [`${block.level} ${block.content.map((c) => c.text).join("")}`] : [],
    );

    expect(headings).toEqual(["1 Application", "2 Art. 1 A", "2 Chapter 1: You", "3 Art. 2 B"]);
  });
});

function form(fields: Field[]): Form {
  return { title: "Application", description: "What a person declares.", groups: [], fields, problems: [] };
}

function field(key: string, label: string, type: Field["type"], overrides: Partial<Field> = {}): Field {
  return { key, path: `https://example.org/lab#${key}`, label, type, required: false, sources: [], ...overrides };
}

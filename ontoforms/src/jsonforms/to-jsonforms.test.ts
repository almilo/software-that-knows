import { describe, expect, test } from "vite-plus/test";
import type { Field, Form } from "../form/form";
import { fieldOfControl, isAnswers, keepAnswers, shownErrors, toJsonForms } from "./to-jsonforms";

describe("toJsonForms()", () => {
  test("makes one schema property for each field, of its type, with its label and limits", () => {
    const { schema } = toJsonForms(
      form([
        field("name", { kind: "text", maxLength: 40, pattern: "^[A-Z]" }, { required: true }),
        field("birthDate", { kind: "date" }, { description: "As in your passport." }),
        field("children", { kind: "integer", minimum: 0 }),
        field("income", { kind: "decimal", minimum: 0, maximum: 1000 }),
        field("insured", { kind: "boolean" }),
        field("status", {
          kind: "choice",
          choices: [
            { key: "employed", label: "Employed" },
            { key: "other", label: "Other" },
          ],
        }),
      ]),
    );

    expect(schema).toEqual({
      type: "object",
      properties: {
        name: { type: "string", title: "The name", maxLength: 40, pattern: "^[A-Z]" },
        birthDate: { type: "string", format: "date", title: "The birthDate", description: "As in your passport." },
        children: { type: "integer", title: "The children", minimum: 0 },
        income: { type: "number", title: "The income", minimum: 0, maximum: 1000 },
        insured: { type: "boolean", title: "The insured" },
        status: {
          type: "string",
          title: "The status",
          oneOf: [
            { const: "employed", title: "Employed" },
            { const: "other", title: "Other" },
          ],
        },
      },
      required: ["name"],
    });
  });

  test("lays the fields out in order, in a group for each sh:PropertyGroup", () => {
    const { uischema } = toJsonForms({
      ...form([field("a", { kind: "text" }), field("b", { kind: "text" }, { group: "you" })]),
      groups: [{ key: "you", label: "You" }],
    });

    expect(uischema).toEqual({
      type: "VerticalLayout",
      elements: [
        { type: "Control", scope: "#/properties/a" },
        { type: "Group", label: "You", elements: [{ type: "Control", scope: "#/properties/b" }] },
      ],
    });
  });
});

describe("isAnswers()", () => {
  test("accepts an object of answers, and nothing else", () => {
    expect([{ name: "Ada", children: 2 }, {}, undefined, null, [], "Ada"].map(isAnswers)).toEqual([
      true,
      true,
      false,
      false,
      false,
      false,
    ]);
  });
});

describe("keepAnswers()", () => {
  test("keeps the answers that still fit their field, and drops the others", () => {
    const { schema } = toJsonForms(form([field("insured", { kind: "boolean" }), field("name", { kind: "text" })]));

    expect(keepAnswers({ insured: "yes", name: "Ada", gone: 1 }, schema)).toEqual({ name: "Ada" });
  });
});

describe("shownErrors()", () => {
  const errors = [
    { keyword: "minimum", instancePath: "/income" },
    { keyword: "pattern", instancePath: "/iban" },
    { keyword: "required", instancePath: "" },
  ];

  test("shows the errors of answered fields, and the missing answers only when asked", () => {
    expect(shownErrors(errors, { income: -1 }, false)).toEqual([errors[0]]);
    expect(shownErrors(errors, { income: -1 }, true)).toEqual([errors[0], errors[2]]);
  });
});

describe("fieldOfControl()", () => {
  test("finds the field of a control by its id, with or without a number", () => {
    const keys = ["age", "ageGroup", "art2", "art21"];

    expect(fieldOfControl("#/properties/age", keys)).toBe("age");
    expect(fieldOfControl("#/properties/ageGroup3", keys)).toBe("ageGroup");
    expect(fieldOfControl("#/properties/art21", keys)).toBe("art21");
    expect(fieldOfControl("#/properties/art22", keys)).toBe("art2");
    expect(fieldOfControl("#/properties/income", keys)).toBeUndefined();
  });
});

function form(fields: Field[]): Form {
  return { title: "Application", groups: [], fields, problems: [] };
}

function field(key: string, type: Field["type"], overrides: Partial<Field> = {}): Field {
  return {
    key,
    path: `https://example.org/lab#${key}`,
    label: `The ${key}`,
    type,
    required: false,
    sources: [],
    ...overrides,
  };
}

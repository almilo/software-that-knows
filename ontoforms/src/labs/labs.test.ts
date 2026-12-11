import { describe, expect, test } from "vite-plus/test";
import { linkedFields } from "../document/document";
import { parseMarkup } from "../document/parse-markup";
import type { Form } from "../form/form";
import { readForm } from "../form/read-form";
import { locateField, splitModel } from "../source/model-source";
import { labs } from "./labs";

describe.each(labs)("lab $id", (lab) => {
  const before = read(lab.model);
  const after = read(lab.amended);
  const keys = after.fields.map((f) => f.key);

  test("both models read as a form, without problems", () => {
    expect([...before.problems, ...after.problems]).toEqual([]);
  });

  test("the amendment changes only the fields, which the learner edits", () => {
    const original = splitModel(lab.model);
    const amended = splitModel(lab.amended);

    expect({ before: amended.before, after: amended.after }).toEqual({
      before: original.before,
      after: original.after,
    });
    expect(amended.fields).not.toBe(original.fields);
  });

  test("Fields finds each field of both models", () => {
    const missing = [
      ...before.fields.filter((f) => locateField(splitModel(lab.model).fields, f.key) === undefined),
      ...after.fields.filter((f) => locateField(splitModel(lab.amended).fields, f.key) === undefined),
    ];

    expect(missing.map((f) => f.key)).toEqual([]);
  });

  test("the spec links to every field of the amended model, and the texts only to its fields", () => {
    const spec = linkedFields(parseMarkup(lab.spec));
    const instructions = linkedFields(parseMarkup(lab.instructions));

    expect([...new Set(spec)].sort()).toEqual([...keys].sort());
    expect(instructions.filter((key) => !keys.includes(key))).toEqual([]);
  });
});

// A model that cannot be read fails the first test, with the parser's message.
function read(model: string): Pick<Form, "fields" | "problems"> {
  const reading = readForm(model);
  return reading.status === "read" ? reading.form : { fields: [], problems: [reading.message] };
}

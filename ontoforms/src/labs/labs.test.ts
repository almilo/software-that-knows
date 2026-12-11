import { describe, expect, test } from "vite-plus/test";
import { linkedFields } from "../document/document";
import { parseMarkup } from "../document/parse-markup";
import { readForm } from "../form/read-form";
import { locateField, splitModel } from "../source/model-source";
import { labs } from "./labs";

describe.each(labs)("lab $id", (lab) => {
  const reading = readForm(lab.model);
  // A model that cannot be read fails the first test, with the parser's message.
  const form = reading.status === "read" ? reading.form : { fields: [], problems: [reading.message] };
  const keys = form.fields.map((f) => f.key);

  test("its model reads as a form, without problems", () => {
    expect(form.problems).toEqual([]);
    expect(keys.length).toBeGreaterThan(0);
  });

  test("the Fields tab finds each field in the fields of its model", () => {
    const { fields } = splitModel(lab.model);

    expect(keys.filter((key) => locateField(fields, key) === undefined)).toEqual([]);
  });

  test("its spec links to every field, and its texts only to fields of the form", () => {
    const spec = linkedFields(parseMarkup(lab.spec));
    const instructions = linkedFields(parseMarkup(lab.instructions));

    expect([...new Set(spec)].sort()).toEqual([...keys].sort());
    expect(instructions.filter((key) => !keys.includes(key))).toEqual([]);
  });
});

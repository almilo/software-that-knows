import { describe, expect, test } from "vite-plus/test";
import { inFieldsLines, joinModel, locateField, splitModel } from "./model-source";

const model = `@prefix ex: <https://example.org/lab#> .

ex:Shape a sh:NodeShape .

# >>> fields: the Fields tab shows and edits this part.
ex:Shape sh:property
  [ sh:path ex:name ; sh:name "Name [full]"@en ] ,
  [ sh:path ex:age ;
    sh:datatype xsd:integer ] .
# <<< fields

ex:Art1 rdfs:label "Art. 1" .
`;

describe("splitModel()", () => {
  test("cuts the fields out of the model, and joinModel() puts them back", () => {
    const parts = splitModel(model);

    expect(parts.fields).toBe(
      'ex:Shape sh:property\n  [ sh:path ex:name ; sh:name "Name [full]"@en ] ,\n  [ sh:path ex:age ;\n    sh:datatype xsd:integer ] .',
    );
    expect(joinModel(parts, parts.fields)).toBe(model);
    expect(joinModel(parts, "ex:Shape sh:property [ sh:path ex:x ] .")).toContain(
      "this part.\nex:Shape sh:property [ sh:path ex:x ] .\n# <<< fields",
    );
  });

  test("takes the whole model as the fields when it has no markers", () => {
    expect(splitModel("ex:a ex:b ex:c .")).toEqual({ before: "", fields: "ex:a ex:b ex:c .", after: "" });
  });
});

describe("inFieldsLines()", () => {
  test("names the line of Fields when the error is in the fields, and the line of Model otherwise", () => {
    const parts = splitModel(model);

    expect(inFieldsLines("Parser error at line 7 between columns 3 and 5", parts)).toBe(
      "Parser error at line 2 of Fields between columns 3 and 5",
    );
    expect(inFieldsLines("Parser error at line 13", parts)).toBe("Parser error at line 13 of Model");
  });
});

describe("locateField()", () => {
  test("finds the property shape of a field, in brackets", () => {
    const { fields } = splitModel(model);
    const found = locateField(fields, "age");

    expect(fields.slice(found!.from, found!.to)).toBe("[ sh:path ex:age ;\n    sh:datatype xsd:integer ]");
  });

  test("ignores brackets in strings", () => {
    const { fields } = splitModel(model);
    const found = locateField(fields, "name");

    expect(fields.slice(found!.from, found!.to)).toBe('[ sh:path ex:name ; sh:name "Name [full]"@en ]');
  });

  test("finds a named property shape up to the end of its statement", () => {
    const turtle =
      "ex:Other a ex:Thing .\n\nex:Age a sh:PropertyShape ;\n  sh:path ex:age ;\n  sh:order 1.5 .\nex:Next a ex:Thing .";
    const found = locateField(turtle, "age");

    expect(turtle.slice(found!.from, found!.to)).toBe(
      "ex:Age a sh:PropertyShape ;\n  sh:path ex:age ;\n  sh:order 1.5 .",
    );
  });

  test("finds nothing for a field that is not there", () => {
    expect(locateField(splitModel(model).fields, "income")).toBeUndefined();
  });
});

import { describe, expect, test } from "vite-plus/test";
import { readForm } from "./read-form";

const prefixes = `
@prefix ex:   <https://example.org/lab#> .
@prefix prov: <http://www.w3.org/ns/prov#> .
@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .
@prefix sh:   <http://www.w3.org/ns/shacl#> .
@prefix xsd:  <http://www.w3.org/2001/XMLSchema#> .
`;

const shape = `
ex:ApplicationShape a sh:NodeShape ;
  sh:targetClass ex:Application ;
  rdfs:label "Application"@en , "Antrag"@de ;
  rdfs:comment "An application."@en .
`;

function read(fields: string, extra = "") {
  return readForm(`${prefixes}${shape}${extra}\nex:ApplicationShape sh:property ${fields} .`);
}

describe("readForm()", () => {
  test("reads the title, and each field with its label and type", () => {
    const reading = read(`
      [ sh:path ex:name ; sh:datatype xsd:string ; sh:name "Name"@en ; sh:order 1 ] ,
      [ sh:path ex:birthDate ; sh:datatype xsd:date ; sh:name "Date of birth"@en ; sh:order 2 ;
        sh:description "As in your passport."@en ] ,
      [ sh:path ex:children ; sh:datatype xsd:integer ; sh:name "Children"@en ; sh:order 3 ] ,
      [ sh:path ex:income ; sh:datatype xsd:decimal ; sh:name "Income"@en ; sh:order 4 ] ,
      [ sh:path ex:insured ; sh:datatype xsd:boolean ; sh:name "Insured"@en ; sh:order 5 ]`);

    expect(reading).toEqual({
      status: "read",
      form: {
        title: "Application",
        description: "An application.",
        groups: [],
        problems: [],
        fields: [
          field({ key: "name", label: "Name", type: { kind: "text" } }),
          field({
            key: "birthDate",
            label: "Date of birth",
            description: "As in your passport.",
            type: { kind: "date" },
          }),
          field({ key: "children", label: "Children", type: { kind: "integer" } }),
          field({ key: "income", label: "Income", type: { kind: "decimal" } }),
          field({ key: "insured", label: "Insured", type: { kind: "boolean" } }),
        ],
      },
    });
  });

  test("reads required answers, limits and sources", () => {
    const reading = read(
      `[ sh:path ex:age ; sh:datatype xsd:integer ; sh:minCount 1 ; sh:minInclusive 18 ; sh:maxInclusive 70 ;
         prov:wasDerivedFrom ex:Art2 , ex:Art1 ] ,
       [ sh:path ex:iban ; sh:datatype xsd:string ; sh:minLength 15 ; sh:maxLength 34 ; sh:pattern "^[A-Z]{2}" ]`,
      `ex:Art1 rdfs:label "Art. 1"@en . ex:Art2 rdfs:label "Art. 2"@en .`,
    );

    expect(reading).toMatchObject({
      form: {
        fields: [
          {
            key: "age",
            required: true,
            type: { kind: "integer", minimum: 18, maximum: 70 },
            sources: ["Art. 1", "Art. 2"],
          },
          { key: "iban", required: false, type: { kind: "text", minLength: 15, maxLength: 34, pattern: "^[A-Z]{2}" } },
        ],
      },
    });
  });

  test("reads the choices of sh:in in their order, with their labels", () => {
    const reading = read(
      `[ sh:path ex:status ; sh:in ( ex:employed ex:selfEmployed ex:other ) ]`,
      `ex:employed rdfs:label "Employed"@en . ex:selfEmployed rdfs:label "Self-employed"@en .`,
    );

    expect(reading).toMatchObject({
      form: {
        fields: [
          {
            key: "status",
            type: {
              kind: "choice",
              choices: [
                { key: "employed", label: "Employed" },
                { key: "selfEmployed", label: "Self-employed" },
                { key: "other", label: "other" },
              ],
            },
          },
        ],
      },
    });
  });

  test("orders the fields by their groups, then by sh:order", () => {
    const reading = read(
      `[ sh:path ex:c ; sh:group ex:second ; sh:order 1 ] ,
       [ sh:path ex:b ; sh:group ex:first ; sh:order 2 ] ,
       [ sh:path ex:a ; sh:group ex:first ; sh:order 1 ]`,
      `ex:first a sh:PropertyGroup ; sh:order 1 ; rdfs:label "First"@en .
       ex:second a sh:PropertyGroup ; sh:order 2 ; rdfs:label "Second"@en .`,
    );

    expect(reading).toMatchObject({
      form: {
        groups: [
          { key: "first", label: "First" },
          { key: "second", label: "Second" },
        ],
        fields: [
          { key: "a", group: "first" },
          { key: "b", group: "first" },
          { key: "c", group: "second" },
        ],
      },
    });
  });

  test("shows an unknown datatype as text, and says so", () => {
    const reading = read(`[ sh:path ex:when ; sh:datatype xsd:gYear ; sh:name "Year"@en ]`);

    expect(reading).toMatchObject({
      form: {
        fields: [{ key: "when", type: { kind: "text" } }],
        problems: ["Year: the form does not know the datatype xsd:gYear, and shows a text field."],
      },
    });
  });

  test("says why a model cannot be read", () => {
    expect(readForm(`${prefixes} ex:a ex:b`)).toMatchObject({ status: "unreadable", message: expect.any(String) });
    expect(readForm(prefixes)).toEqual({
      status: "unreadable",
      message: "The model has no sh:NodeShape with a sh:targetClass: there is no form.",
    });
  });
});

function field(overrides: { key: string; label: string; description?: string; type: object }) {
  return { path: `https://example.org/lab#${overrides.key}`, required: false, sources: [], ...overrides };
}

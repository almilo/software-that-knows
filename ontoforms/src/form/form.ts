// The form that a model describes, as the rest of the app sees it: no RDF, only what a form needs. read-form.ts
// reads it from the SHACL shapes of a model.

export type Form = {
  title: string; // rdfs:label of the sh:NodeShape
  description?: string; // its rdfs:comment
  groups: Group[]; // the sh:PropertyGroups that the fields use, in sh:order
  fields: Field[]; // the sh:property shapes: in the order of their groups, then in sh:order
  problems: string[]; // what the reader could not understand, and what it did instead
};

export type Group = { key: string; label: string };

export type Field = {
  key: string; // the local name of sh:path: the name of the answer in the form data
  path: string; // sh:path
  label: string; // sh:name
  description?: string; // sh:description
  group?: string; // the key of its sh:group
  type: FieldType;
  required: boolean; // sh:minCount 1
  sources: string[]; // rdfs:label of each prov:wasDerivedFrom: where the field comes from
};

export type FieldType =
  | { kind: "text"; minLength?: number; maxLength?: number; pattern?: string } // xsd:string
  | { kind: "date" } // xsd:date
  | { kind: "integer"; minimum?: number; maximum?: number } // xsd:integer
  | { kind: "decimal"; minimum?: number; maximum?: number } // xsd:decimal, xsd:double
  | { kind: "boolean" } // xsd:boolean
  | { kind: "choice"; choices: Choice[] }; // sh:in

export type Choice = { key: string; label: string }; // the local name and rdfs:label of a member of sh:in

export type FormReading = { status: "read"; form: Form } | { status: "unreadable"; message: string };

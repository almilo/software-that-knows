// A text that the playground shows: the ordinance of a lab (Spec), the ordinance that the model writes back
// (To spec) and the instructions of a lab. Its parts can name a field of the form, and the playground links them
// to it.

export type Document = Block[];

export type Block =
  | { kind: "heading"; level: 1 | 2 | 3; content: Inline[] }
  | { kind: "paragraph"; content: Inline[] }
  | { kind: "list"; ordered: boolean; items: Inline[][] };

export type Inline =
  | { kind: "text"; text: string }
  | { kind: "code"; text: string }
  | { kind: "field"; field: string; text: string }; // field: the key of the field that the text is about

// The keys of the fields that a document links to.
export function linkedFields(document: Document) {
  return document
    .flatMap((block) => (block.kind === "list" ? block.items.flat() : block.content))
    .flatMap((inline) => (inline.kind === "field" ? [inline.field] : []));
}

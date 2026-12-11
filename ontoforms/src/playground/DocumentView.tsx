// Shows a document (document/document.ts): an ordinance, or the instructions of a lab. A text about a field is a
// link to it, unless the form has no such field (the learner changed its sh:path).
import type { Block, Document, Inline } from "../document/document";

const headings = { 1: "h2", 2: "h3", 3: "h4" } as const; // h1 is the app's

type Links = { fields: string[]; onShowField: (key: string) => void };
type Props = Links & { document: Document };

export function DocumentView({ document, ...links }: Props) {
  return <div className="document">{document.map((block, index) => blockElement(block, index, links))}</div>;
}

function blockElement(block: Block, key: number, links: Links) {
  switch (block.kind) {
    case "heading": {
      const Heading = headings[block.level];
      return <Heading key={key}>{inlines(block.content, links)}</Heading>;
    }
    case "paragraph":
      return <p key={key}>{inlines(block.content, links)}</p>;
    case "list": {
      const List = block.ordered ? "ol" : "ul";
      return (
        <List key={key}>
          {block.items.map((item, index) => (
            <li key={index}>{inlines(item, links)}</li>
          ))}
        </List>
      );
    }
  }
}

function inlines(content: Inline[], { fields, onShowField }: Links) {
  return content.map((inline, index) => {
    switch (inline.kind) {
      case "text":
        return inline.text;
      case "code":
        return <code key={index}>{inline.text}</code>;
      case "field":
        return fields.includes(inline.field) ? (
          <a
            key={index}
            href={`#${inline.field}`}
            className="field-link"
            title={`Show the field ${inline.field} in Fields`}
            onClick={(event) => {
              event.preventDefault(); // The address names the lab, not the field.
              onShowField(inline.field);
            }}
          >
            {inline.text}
          </a>
        ) : (
          <span key={index} className="field-missing" title={`The form has no field ${inline.field}`}>
            {inline.text}
          </span>
        );
    }
  });
}

// Shows a document (document/document.ts): the ordinance, or the instructions of a lab.
import type { Block, Document, Inline } from "../document/document";

export function DocumentView({ document }: { document: Document }) {
  return <div className="document">{document.map((block, index) => blockElement(block, index))}</div>;
}

function blockElement(block: Block, key: number) {
  switch (block.kind) {
    case "heading": {
      const Heading = `h${block.level + 1}` as "h2" | "h3" | "h4"; // h1 is the app's
      return <Heading key={key}>{inlines(block.content)}</Heading>;
    }
    case "paragraph":
      return <p key={key}>{inlines(block.content)}</p>;
    case "list": {
      const List = block.ordered ? "ol" : "ul";
      return (
        <List key={key}>
          {block.items.map((item, index) => (
            <li key={index}>{inlines(item)}</li>
          ))}
        </List>
      );
    }
  }
}

function inlines(content: Inline[]) {
  return content.map((inline, index) => {
    switch (inline.kind) {
      case "text":
        return inline.text;
      case "code":
        return <code key={index}>{inline.text}</code>;
      case "field":
        return (
          <span key={index} className="field-text">
            {inline.text}
          </span>
        );
    }
  });
}

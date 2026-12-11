// Reads the few parts of Markdown that the texts of a lab use: headings (#, ##, ###), paragraphs, lists (- or 1. ), code
// (`xsd:date`) and links to a field of the form ([the date of birth](field:birthDate)).
import type { Block, Document, Inline } from "./document";

export function parseMarkup(markup: string): Document {
  return markup
    .trim()
    .split(/\n\s*\n/)
    .map((block) => parseBlock(block.trim()));
}

function parseBlock(block: string): Block {
  const heading = /^(#{1,3}) (.*)$/.exec(block);
  if (heading) return { kind: "heading", level: heading[1]!.length as 1 | 2 | 3, content: parseInline(heading[2]!) };
  const marker = /^(- |\d+\. )/.exec(block)?.[1];
  if (marker) {
    const ordered = marker !== "- ";
    const items = block
      .split(ordered ? /\n(?=\d+\. )/ : /\n(?=- )/)
      .map((item) => parseInline(joinLines(item.replace(/^(- |\d+\. )/, ""))));
    return { kind: "list", ordered, items };
  }
  return { kind: "paragraph", content: parseInline(joinLines(block)) };
}

function parseInline(text: string): Inline[] {
  const parts = text.split(/(\[[^\]]+\]\(field:[^)]+\)|`[^`]+`)/).filter((part) => part !== "");
  return parts.map((part): Inline => {
    const link = /^\[([^\]]+)\]\(field:([^)]+)\)$/.exec(part);
    if (link) return { kind: "field", field: link[2]!, text: link[1]! };
    if (part.startsWith("`") && part.endsWith("`")) return { kind: "code", text: part.slice(1, -1) };
    return { kind: "text", text: part };
  });
}

function joinLines(text: string) {
  return text
    .split("\n")
    .map((line) => line.trim())
    .join(" ");
}

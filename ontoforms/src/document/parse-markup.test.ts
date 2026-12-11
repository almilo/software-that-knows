import { describe, expect, test } from "vite-plus/test";
import { parseMarkup } from "./parse-markup";

describe("parseMarkup()", () => {
  test("reads headings, paragraphs and lists, separated by empty lines", () => {
    const markup =
      "# Title\n\nA paragraph\non two lines.\n\n## Art. 1\n\n- one\n- two\n  continued\n\n1. first\n2. second";

    expect(parseMarkup(markup)).toEqual([
      { kind: "heading", level: 1, content: [{ kind: "text", text: "Title" }] },
      { kind: "paragraph", content: [{ kind: "text", text: "A paragraph on two lines." }] },
      { kind: "heading", level: 2, content: [{ kind: "text", text: "Art. 1" }] },
      {
        kind: "list",
        ordered: false,
        items: [[{ kind: "text", text: "one" }], [{ kind: "text", text: "two continued" }]],
      },
      {
        kind: "list",
        ordered: true,
        items: [[{ kind: "text", text: "first" }], [{ kind: "text", text: "second" }]],
      },
    ]);
  });

  test("reads links to fields and code in a text", () => {
    expect(parseMarkup("States [the date](field:birthDate) as `xsd:date`.")).toEqual([
      {
        kind: "paragraph",
        content: [
          { kind: "text", text: "States " },
          { kind: "field", field: "birthDate", text: "the date" },
          { kind: "text", text: " as " },
          { kind: "code", text: "xsd:date" },
          { kind: "text", text: "." },
        ],
      },
    ]);
  });
});

// The Turtle text of a model, as text: the part of it that the Fields tab edits, and where a field is in it. The
// markers are comment lines, so the model stays valid Turtle with or without them.
const BEGIN = "# >>> fields";
const END = "# <<< fields";

export type ModelParts = { before: string; fields: string; after: string };
export type Range = { from: number; to: number };

// Cuts the model at its markers: the lines between them are the fields. Without markers, all of it is.
export function splitModel(model: string): ModelParts {
  const lines = model.split("\n");
  const begin = lines.findIndex((line) => line.startsWith(BEGIN));
  const end = lines.findIndex((line, index) => index > begin && line.startsWith(END));
  if (begin < 0 || end < 0) return { before: "", fields: model, after: "" };
  return {
    before: `${lines.slice(0, begin + 1).join("\n")}\n`,
    fields: lines.slice(begin + 1, end).join("\n"),
    after: `\n${lines.slice(end).join("\n")}`,
  };
}

export function joinModel(parts: ModelParts, fields: string) {
  return `${parts.before}${fields}${parts.after}`;
}

// A message of the parser names a line of the whole model. Names the line of Fields instead, when it is one.
export function inFieldsLines(message: string, parts: ModelParts) {
  const first = parts.before.split("\n").length; // the first line of the fields, counting from 1
  const count = parts.fields.split("\n").length;
  return message.replaceAll(/\bline (\d+)/g, (text, line: string) => {
    const inFields = Number(line) - first + 1;
    if (parts.before === "") return text;
    return inFields >= 1 && inFields <= count ? `line ${inFields} of Fields` : `line ${line} of Model`;
  });
}

// Where the property shape of a field is: the brackets around its sh:path, or, for a named shape, its statement.
export function locateField(turtle: string, key: string): Range | undefined {
  const structure = scan(turtle);
  const path = new RegExp(`sh:path\\s+(?:[\\w-]*:${escape(key)}|<[^>]*[#/]${escape(key)}>)(?=[\\s;,\\].])`, "g");
  const match = [...turtle.matchAll(path)].find((m) => structure.isCode(m.index));
  if (!match) return undefined;
  const at = match.index;
  const brackets = structure.brackets.filter((b) => b.from < at && at < b.to).sort((a, b) => b.from - a.from)[0];
  if (brackets) return brackets;
  const end = structure.statementEnds.find((e) => e > at) ?? turtle.length;
  const start = structure.statementStarts.filter((s) => s <= at).at(-1) ?? 0;
  return { from: start, to: end };
}

type Structure = {
  brackets: Range[]; // [ ... ]: from the [ to after the ]
  statementStarts: number[]; // where each statement begins
  statementEnds: number[]; // after the . that ends each statement
  isCode: (index: number) => boolean; // false in strings, comments and IRIs
};

// One pass over the text. Strings, comments and IRIs can hold any character, so brackets and dots count only
// outside them: the pass skips them whole.
function scan(turtle: string): Structure {
  type State = { skipTo: number; open: number[]; depth: number; brackets: Range[]; ends: number[]; skipped: Range[] };
  function step(s: State, char: string, index: number): State {
    if (index < s.skipTo) return s;
    function skip(to: number): State {
      return { ...s, skipTo: to, skipped: [...s.skipped, { from: index, to }] };
    }
    if (char === "#") return skip(lineEnd(turtle, index));
    if (char === "<") return skip(turtle.indexOf(">", index) + 1 || turtle.length);
    if (char === '"' || char === "'") return skip(stringEnd(turtle, index));
    if (char === "[") return { ...s, open: [...s.open, index], depth: s.depth + 1 };
    if (char === "]") {
      const from = s.open.at(-1);
      const brackets = from === undefined ? s.brackets : [...s.brackets, { from, to: index + 1 }];
      return { ...s, open: s.open.slice(0, -1), depth: s.depth - 1, brackets };
    }
    if (char === "(") return { ...s, depth: s.depth + 1 };
    if (char === ")") return { ...s, depth: s.depth - 1 };
    const next = turtle[index + 1];
    const endsStatement = char === "." && s.depth === 0 && (next === undefined || /\s/.test(next));
    return endsStatement ? { ...s, ends: [...s.ends, index + 1] } : s;
  }
  const initial: State = { skipTo: 0, open: [], depth: 0, brackets: [], ends: [], skipped: [] };
  const final = turtle.split("").reduce(step, initial); // UTF-16 units, as the indices of the text
  const comments = final.skipped.filter((r) => turtle[r.from] === "#");
  return {
    brackets: final.brackets,
    statementStarts: [0, ...final.ends].map((end) => nextCode(turtle, end, comments)),
    statementEnds: final.ends,
    isCode: (index) => !final.skipped.some((r) => r.from <= index && index < r.to),
  };
}

// The first index after `from` that is neither white space nor in a comment.
function nextCode(turtle: string, from: number, comments: Range[]): number {
  const comment = comments.find((c) => c.from === from);
  if (comment) return nextCode(turtle, comment.to, comments);
  return /\s/.test(turtle[from] ?? "") ? nextCode(turtle, from + 1, comments) : from;
}

function lineEnd(turtle: string, from: number) {
  const end = turtle.indexOf("\n", from);
  return end < 0 ? turtle.length : end;
}

// After the closing quote of the string that begins at `from`: "…", '…', """…""" or '''…'''.
function stringEnd(turtle: string, from: number) {
  const quote = turtle[from]!;
  const long = turtle.startsWith(quote.repeat(3), from);
  const delimiter = long ? quote.repeat(3) : quote;
  function search(index: number): number {
    const found = turtle.indexOf(delimiter, index);
    if (found < 0) return turtle.length;
    return isEscaped(turtle, found) ? search(found + 1) : found + delimiter.length;
  }
  return search(from + delimiter.length);
}

function isEscaped(turtle: string, index: number) {
  const backslashes = /\\*$/.exec(turtle.slice(0, index))![0].length;
  return backslashes % 2 === 1;
}

function escape(text: string) {
  return text.replaceAll(/[.*+?^${}()|[\]\\]/g, String.raw`\$&`);
}

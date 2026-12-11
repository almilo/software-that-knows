// A code editor (CodeMirror), for Turtle or JSON. It edits `value` when it has `onChange`, and shows it read-only
// otherwise.
// `excerpt` marks the lines of a part of the text. `reveal` marks a part, scrolls to it and puts the cursor there:
// each new object reveals again, so the same field can be shown twice.
import { HighlightStyle, StreamLanguage, syntaxHighlighting, type StreamParser } from "@codemirror/language";
import { tags } from "@lezer/highlight";
import { json } from "@codemirror/legacy-modes/mode/javascript";
import { turtle } from "@codemirror/legacy-modes/mode/turtle";
import { EditorSelection, EditorState, RangeSetBuilder, StateEffect, StateField } from "@codemirror/state";
import { Decoration, EditorView, type DecorationSet } from "@codemirror/view";
import { basicSetup } from "codemirror";
import { useEffect, useEffectEvent, useRef } from "react";
import type { Range } from "../source/model-source";

// The legacy Turtle mode calls a local name a comment when it starts in upper case, and a keyword otherwise: here they
// are a class and a property.
const turtleNames: StreamParser<unknown> = {
  ...turtle,
  token(stream, state) {
    const start = stream.pos;
    const style = turtle.token(stream, state);
    if (style === "comment" && stream.string[start] !== "#") return "typeName";
    if (style === "keyword") return "propertyName";
    return style;
  },
};

// The legacy JSON mode calls keys and values strings: here a string before a colon is a key.
const jsonKeys: StreamParser<unknown> = {
  ...json,
  token(stream, state) {
    const style = json.token(stream, state);
    return style === "string" && /^\s*:/.test(stream.string.slice(stream.pos)) ? "propertyName" : style;
  },
};

const languages = { turtle: turtleNames, json: jsonKeys };

type Props = {
  label: string;
  language?: keyof typeof languages; // Turtle, unless said otherwise
  value: string;
  onChange?: (value: string) => void;
  excerpt?: Range;
  reveal?: { range?: Range };
};

export function CodeEditor({ label, language = "turtle", value, onChange, excerpt, reveal }: Props) {
  const parent = useRef<HTMLDivElement>(null);
  const view = useRef<EditorView>(null);
  const changed = useEffectEvent((text: string) => onChange?.(text));

  useEffect(() => {
    const editor = new EditorView({
      parent: parent.current!,
      state: EditorState.create({
        doc: value,
        extensions: [
          basicSetup,
          StreamLanguage.define(languages[language]),
          syntaxHighlighting(quiet),
          EditorState.readOnly.of(onChange === undefined),
          EditorView.contentAttributes.of({ "aria-label": label }),
          excerptLines,
          revealedMark,
          EditorView.updateListener.of((update) => {
            if (update.docChanged) changed(update.state.doc.toString());
          }),
        ],
      }),
    });
    view.current = editor;
    return () => editor.destroy();
    // oxlint-disable-next-line react-hooks/exhaustive-deps -- CodeMirror owns its state: create it once, then update it.
  }, []);

  useEffect(() => {
    const editor = view.current!;
    const current = editor.state.doc.toString();
    if (current !== value) editor.dispatch({ changes: { from: 0, to: current.length, insert: value } });
    editor.dispatch({ effects: markExcerpt.of(excerpt) });
  }, [value, excerpt]);

  useEffect(() => {
    const range = reveal?.range;
    if (!range) return;
    const editor = view.current!;
    // CodeMirror centres the range in every scrolling ancestor, the window too: the window stays where it is.
    const { scrollX, scrollY } = window;
    editor.dispatch({
      selection: EditorSelection.cursor(range.from),
      effects: [markRevealed.of(range), EditorView.scrollIntoView(range.from, { y: "center" })],
    });
    editor.contentDOM.focus({ preventScroll: true });
    requestAnimationFrame(() => window.scrollTo(scrollX, scrollY));
  }, [reveal]);

  return <div className="code-editor" ref={parent} />;
}

// A quiet palette on the neutral look of the playground: prefixes muted, properties blue, classes teal, values green
// and amber.
const quiet = HighlightStyle.define([
  { tag: tags.comment, color: "#a1a1aa", fontStyle: "italic" },
  { tag: [tags.string, tags.special(tags.string)], color: "#15803d" },
  { tag: [tags.number, tags.bool, tags.null], color: "#b45309" },
  { tag: [tags.keyword, tags.meta], color: "#7c3aed" },
  { tag: tags.propertyName, color: "#1d4ed8" },
  { tag: tags.typeName, color: "#0e7490", fontWeight: "500" },
  { tag: tags.atom, color: "#9333ea" },
  { tag: tags.special(tags.variableName), color: "#71717a" },
  { tag: tags.variableName, color: "#18181b" },
  { tag: [tags.operator, tags.punctuation, tags.bracket], color: "#71717a" },
]);

const markRevealed = StateEffect.define<Range>();
const revealed = Decoration.mark({ class: "cm-revealed" });

const revealedMark = StateField.define<DecorationSet>({
  create: () => Decoration.none,
  update(marks, transaction) {
    const effect = transaction.effects.find((e) => e.is(markRevealed));
    if (!effect) return marks.map(transaction.changes);
    const { from, to } = effect.value as Range;
    return Decoration.set(to > from ? [revealed.range(from, to)] : []);
  },
  provide: (field) => EditorView.decorations.from(field),
});

const markExcerpt = StateEffect.define<Range | undefined>();
const excerptLine = Decoration.line({ class: "cm-excerpt" });

const excerptLines = StateField.define<DecorationSet>({
  create: () => Decoration.none,
  update(lines, transaction) {
    const effect = transaction.effects.find((e) => e.is(markExcerpt));
    if (!effect) return lines.map(transaction.changes);
    const range = effect.value as Range | undefined;
    const builder = new RangeSetBuilder<Decoration>();
    if (range && range.to > range.from) {
      const { doc } = transaction.state;
      const first = doc.lineAt(range.from).number;
      const last = doc.lineAt(Math.min(range.to, doc.length)).number;
      Array.from({ length: last - first + 1 }, (_, i) => doc.line(first + i)).forEach((line) =>
        builder.add(line.from, line.from, excerptLine),
      );
    }
    return builder.finish();
  },
  provide: (field) => EditorView.decorations.from(field),
});

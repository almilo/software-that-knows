// The right panel: the form that the model makes, rendered by JSON Forms, and the answers as data. With Find in
// model on, a click on a field shows its property shape in Fields instead of answering it. The field in focus is
// marked.
import { createAjv } from "@jsonforms/core";
import { JsonForms } from "@jsonforms/react";
import { vanillaCells, vanillaRenderers } from "@jsonforms/vanilla-renderers";
import { useEffect, useMemo, useRef, useState, type MouseEvent } from "react";
import type { Form } from "../form/form";
import {
  fieldOfControl,
  keepAnswers,
  shownErrors,
  isAnswers,
  type Answers,
  type JsonFormsSchemas,
} from "../jsonforms/to-jsonforms";

type Props = {
  form: Form | undefined;
  rendered: JsonFormsSchemas | undefined; // the form for JSON Forms
  error: string | undefined;
  focused: string | undefined; // the key of the field in focus
  onShowField: (key: string) => void;
};

const ajv = createAjv();

export function FormPanel({ form, rendered, error, focused, onShowField }: Props) {
  const [answers, setAnswers] = useState<Answers>({});
  const [checkMissing, setCheckMissing] = useState(false);
  const [finding, setFinding] = useState(false);
  const container = useRef<HTMLDivElement>(null);
  const keys = useMemo(() => form?.fields.map((f) => f.key) ?? [], [form]);
  const validate = useMemo(() => rendered && ajv.compile(rendered.schema), [rendered]);
  const data = useMemo(() => rendered && keepAnswers(answers, rendered.schema), [answers, rendered]);
  const errors = useMemo(() => {
    if (!validate || !data) return [];
    validate(data);
    return shownErrors(validate.errors ?? [], data, checkMissing);
  }, [validate, data, checkMissing]);

  // JSON Forms renders the controls, so the panel finds them in the page.
  useEffect(() => {
    const controls = [...(container.current?.querySelectorAll<HTMLElement>(".control") ?? [])];
    const marked = controls.map((control) => {
      const isFocused = focused !== undefined && fieldOfControl(control.id, keys) === focused;
      control.classList.toggle("is-focused", isFocused);
      return isFocused ? control : undefined;
    });
    marked.find(Boolean)?.scrollIntoView({ block: "nearest" });
  }, [focused, keys, data, errors]);

  function change(next: Answers = {}) {
    if (JSON.stringify(next) !== JSON.stringify(data)) setAnswers(next);
  }

  function fieldAt(event: MouseEvent) {
    const control = isElement(event.target) ? event.target.closest(".control") : null;
    return finding && control ? fieldOfControl(control.id, keys) : undefined;
  }

  // In Find in model, a field neither takes the focus nor an answer.
  function hold(event: MouseEvent) {
    if (fieldAt(event) === undefined) return;
    event.preventDefault();
    event.stopPropagation();
  }

  function find(event: MouseEvent) {
    const key = fieldAt(event);
    if (key === undefined) return;
    hold(event);
    onShowField(key);
  }

  return (
    <section className="panel form-panel" aria-label="Form">
      {error && (
        <div className="error" role="alert">
          <strong>The model is not valid Turtle.</strong> {error}
          {form && " The form shows the last model that was."}
        </div>
      )}
      {form && rendered && (
        <>
          <div className="form-title">
            <h2>{form.title}</h2>
            <button type="button" aria-pressed={finding} onClick={() => setFinding(!finding)}>
              Find in model
            </button>
          </div>
          {form.description && <p className="hint">{form.description}</p>}
          {finding && (
            <p className="finding" role="status">
              Click a field to see where the model defines it. Turn Find in model off to answer the form.
            </p>
          )}
          {form.problems.length > 0 && (
            <ul className="problems" aria-label="Problems">
              {form.problems.map((problem) => (
                <li key={problem}>{problem}</li>
              ))}
            </ul>
          )}
          <div
            className="form"
            ref={container}
            data-finding={finding || undefined}
            onMouseDownCapture={hold}
            onClickCapture={find}
          >
            <JsonForms
              schema={rendered.schema}
              uischema={rendered.uischema}
              data={data}
              renderers={vanillaRenderers}
              cells={vanillaCells}
              config={{ showUnfocusedDescription: true }}
              validationMode="NoValidation"
              additionalErrors={errors}
              onChange={(event) => change(isAnswers(event.data) ? event.data : {})}
            />
          </div>
          <label className="check-missing">
            <input type="checkbox" checked={checkMissing} onChange={(e) => setCheckMissing(e.target.checked)} />
            Show the missing answers
          </label>
          <details className="answers">
            <summary>The answers, as data</summary>
            <pre>{JSON.stringify(data, null, 2)}</pre>
          </details>
        </>
      )}
    </section>
  );
}

// The target of a mouse event is an element, or the document when the pointer is outside every element.
function isElement(target: EventTarget): target is Element {
  return "closest" in target;
}

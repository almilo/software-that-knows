// The right panel: the form that the model makes, rendered by JSON Forms, and the answers as data.
import { createAjv } from "@jsonforms/core";
import { JsonForms } from "@jsonforms/react";
import { vanillaCells, vanillaRenderers } from "@jsonforms/vanilla-renderers";
import { useMemo, useState } from "react";
import type { Form } from "../form/form";
import { keepAnswers, shownErrors, toJsonForms, type Answers } from "../jsonforms/to-jsonforms";

type Props = { form: Form | undefined; error: string | undefined };

const ajv = createAjv();

export function FormPanel({ form, error }: Props) {
  const [answers, setAnswers] = useState<Answers>({});
  const [checkMissing, setCheckMissing] = useState(false);
  const rendered = useMemo(() => form && toJsonForms(form), [form]);
  const validate = useMemo(() => rendered && ajv.compile(rendered.schema), [rendered]);
  const data = useMemo(() => rendered && keepAnswers(answers, rendered.schema), [answers, rendered]);
  const errors = useMemo(() => {
    if (!validate || !data) return [];
    validate(data);
    return shownErrors(validate.errors ?? [], data, checkMissing);
  }, [validate, data, checkMissing]);

  function change(next: Answers = {}) {
    if (JSON.stringify(next) !== JSON.stringify(data)) setAnswers(next);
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
          <h2>{form.title}</h2>
          {form.description && <p className="hint">{form.description}</p>}
          {form.problems.length > 0 && (
            <ul className="problems" aria-label="Problems">
              {form.problems.map((problem) => (
                <li key={problem}>{problem}</li>
              ))}
            </ul>
          )}
          <div className="form">
            <JsonForms
              schema={rendered.schema}
              uischema={rendered.uischema}
              data={data}
              renderers={vanillaRenderers}
              cells={vanillaCells}
              config={{ showUnfocusedDescription: true }}
              validationMode="NoValidation"
              additionalErrors={errors}
              onChange={(event) => change(event.data)}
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

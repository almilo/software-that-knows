// The left panel: the lab's model and texts, in tabs.
import { useMemo, type ReactNode } from "react";
import { parseMarkup } from "../document/parse-markup";
import type { Form } from "../form/form";
import type { Lab } from "../labs/labs";
import { toSpec } from "../prose/to-spec";
import type { Range } from "../source/model-source";
import { DocumentView } from "./DocumentView";
import { TurtleEditor } from "./TurtleEditor";
import type { Focus, Tab } from "./use-playground";

type Props = {
  lab: Lab;
  tab: Tab;
  onTab: (tab: Tab) => void;
  fields: string;
  onEditFields: (fields: string) => void;
  model: string;
  excerpt: Range;
  form: Form | undefined;
  focus: Focus | undefined;
  onShowField: (key: string) => void;
};

const tabs: { id: Tab; label: string }[] = [
  { id: "fields", label: "Fields" },
  { id: "spec", label: "Spec" },
  { id: "model", label: "Model" },
  { id: "toSpec", label: "To spec" },
  { id: "lab", label: "Lab" },
];

export function ModelPanel(props: Props) {
  const { lab, tab, onTab, fields, onEditFields, model, excerpt, form, focus, onShowField } = props;
  const spec = useMemo(() => parseMarkup(lab.spec), [lab]);
  const written = useMemo(() => form && toSpec(form), [form]);
  const links = { fields: form?.fields.map((f) => f.key) ?? [], onShowField };
  const lost = focus && !focus.range ? focus.key : undefined;
  const instructions = useMemo(() => parseMarkup(lab.instructions), [lab]);
  const panels: Record<Tab, ReactNode> = {
    fields: (
      <>
        <p className="hint">
          The fields of the form: the property shapes of the model. Edit them, and the form follows.
        </p>
        {lost && (
          <p className="error" role="status">
            Fields has no property shape with the sh:path {lost}. Did its sh:path change?
          </p>
        )}
        <TurtleEditor
          key={lab.id}
          label="Fields"
          value={fields}
          onChange={onEditFields}
          {...(focus && { reveal: focus })}
        />
      </>
    ),
    spec: <DocumentView document={spec} {...links} />,
    model: (
      <>
        <p className="hint">The whole model. The marked lines are the fields, which you edit in Fields.</p>
        <TurtleEditor label="Model" value={model} excerpt={excerpt} />
      </>
    ),
    toSpec: (
      <>
        <p className="hint">The model written back as an ordinance, by a program. Compare it with the Spec.</p>
        {written && <DocumentView document={written} {...links} />}
      </>
    ),
    lab: <DocumentView document={instructions} {...links} />,
  };

  return (
    <section className="panel model-panel" aria-label="Model">
      <div role="tablist" className="tabs">
        {tabs.map(({ id, label }) => (
          <button
            key={id}
            type="button"
            role="tab"
            id={`tab-${id}`}
            aria-selected={tab === id}
            aria-controls={`panel-${id}`}
            onClick={() => onTab(id)}
          >
            {label}
          </button>
        ))}
      </div>
      {tabs.map(({ id }) => (
        <div key={id} role="tabpanel" id={`panel-${id}`} aria-labelledby={`tab-${id}`} hidden={tab !== id}>
          {panels[id]}
        </div>
      ))}
    </section>
  );
}

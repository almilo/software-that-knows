// Below the playground: the two files that JSON Forms renders the form from, as the model makes them. The learner
// scrolls down to see what the renderer gets: it knows nothing of RDF.
import type { JsonFormsSchemas } from "../jsonforms/to-jsonforms";
import { CodeEditor } from "./CodeEditor";

export function SchemaPanels({ schemas }: { schemas: JsonFormsSchemas | undefined }) {
  if (!schemas) return null;
  return (
    <section className="schemas" aria-label="JSON Forms">
      <div className="schemas-intro">
        <p className="eyebrow">Under the hood</p>
        <h2>What JSON Forms gets</h2>
        <p className="hint">
          The form above is rendered by JSON Forms from these two files, which the model makes. They change with every
          edit of Fields.
        </p>
      </div>
      <div className="schema-panels">
        <div className="panel">
          <header>
            <h3>
              <code>schema.json</code> The answers
            </h3>
            <p className="hint">JSON Schema: a property for each field, with its type, its limits and its choices.</p>
          </header>
          <CodeEditor label="JSON Schema" language="json" value={json(schemas.schema)} />
        </div>
        <div className="panel">
          <header>
            <h3>
              <code>uischema.json</code> The layout
            </h3>
            <p className="hint">UI schema: the controls in their order, in a group for each property group.</p>
          </header>
          <CodeEditor label="UI schema" language="json" value={json(schemas.uischema)} />
        </div>
      </div>
    </section>
  );
}

function json(value: unknown) {
  return JSON.stringify(value, null, 2);
}

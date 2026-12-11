import { FormPanel } from "./FormPanel";
import { Header } from "./Header";
import { ModelPanel } from "./ModelPanel";
import { SchemaPanels } from "./SchemaPanels";
import "./playground.css";
import { usePlayground } from "./use-playground";

// The playground fills the window; the JSON Forms schemas are below it, for the learner who scrolls down.
export function Playground() {
  const playground = usePlayground();
  const { lab } = playground;

  return (
    <>
      <div className="playground">
        <Header labs={playground.labs} lab={lab} edited={playground.edited} onReset={playground.resetLab} />
        <main className="panels">
          <ModelPanel
            lab={lab}
            tab={playground.tab}
            onTab={playground.setTab}
            fields={playground.fields}
            onEditFields={playground.editFields}
            model={playground.model}
            excerpt={playground.excerpt}
            form={playground.form}
            focus={playground.focus}
            onShowField={playground.showField}
          />
          <FormPanel
            key={lab.id}
            form={playground.form}
            rendered={playground.jsonForms}
            error={playground.error}
            focused={playground.focus?.key}
            onShowField={playground.showField}
          />
        </main>
      </div>
      <SchemaPanels schemas={playground.jsonForms} />
    </>
  );
}

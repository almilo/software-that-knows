import { FormPanel } from "./FormPanel";
import { Header } from "./Header";
import { ModelPanel } from "./ModelPanel";
import "./playground.css";
import { usePlayground } from "./use-playground";

export function Playground() {
  const playground = usePlayground();
  const { lab } = playground;

  return (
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
          error={playground.error}
          focused={playground.focus?.key}
          onShowField={playground.showField}
        />
      </main>
    </div>
  );
}

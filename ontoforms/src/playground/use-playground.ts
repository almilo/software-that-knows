// The state of the playground: the lab (in the address, #types), the learner's edits of the fields of each lab,
// the open tab, the form that the model makes and its JSON Forms schemas, and the field in focus: the one that the learner last asked to
// see, from a text or from the form.
import { useMemo, useState, useSyncExternalStore } from "react";
import type { Form, FormReading } from "../form/form";
import { readForm } from "../form/read-form";
import { toJsonForms } from "../jsonforms/to-jsonforms";
import { labs } from "../labs/labs";
import { inFieldsLines, joinModel, locateField, splitModel, type Range } from "../source/model-source";

export type Tab = "fields" | "spec" | "model" | "toSpec" | "lab";

// The field in focus, and where its property shape is in Fields: nowhere when its sh:path changed.
export type Focus = { lab: string; key: string; range?: Range };

export function usePlayground() {
  const lab = useLab();
  const [edits, setEdits] = useState<Record<string, string>>({});
  const [tab, setTab] = useState<Tab>("fields");
  const [focus, setFocus] = useState<Focus>();
  const parts = useMemo(() => splitModel(lab.model), [lab]);
  const fields = edits[lab.id] ?? parts.fields;
  const model = joinModel(parts, fields);
  const reading = useMemo(() => readForm(model), [model]);
  const excerpt = useMemo(
    () => ({ from: parts.before.length, to: parts.before.length + fields.length }),
    [parts, fields],
  ); // where the fields are in the model
  const form = useLastForm(reading);
  const jsonForms = useMemo(() => form && toJsonForms(form), [form]);

  function editFields(text: string) {
    setEdits((all) => ({ ...all, [lab.id]: text }));
  }

  // Opens Fields at the property shape of the field. A new object each time: showing a field again reveals it again.
  function showField(key: string) {
    const range = locateField(fields, key);
    setTab("fields");
    setFocus({ lab: lab.id, key, ...(range && { range }) });
  }

  function resetLab() {
    setEdits((all) => Object.fromEntries(Object.entries(all).filter(([id]) => id !== lab.id)));
  }

  return {
    labs,
    lab,
    edited: fields !== parts.fields,
    resetLab,
    tab,
    setTab,
    fields,
    editFields,
    model,
    excerpt,
    error: reading.status === "unreadable" ? inFieldsLines(reading.message, parts) : undefined,
    form,
    jsonForms,
    focus: focus?.lab === lab.id ? focus : undefined,
    showField,
  };
}

export function selectLab(id: string) {
  window.location.hash = id;
}

// The lab named in the address, or the first.
function useLab() {
  const hash = useSyncExternalStore(subscribeToHash, () => window.location.hash.slice(1));
  return labs.find((lab) => lab.id === hash) ?? labs[0]!;
}

function subscribeToHash(onChange: () => void) {
  window.addEventListener("hashchange", onChange);
  return () => window.removeEventListener("hashchange", onChange);
}

// While the learner types, the model is often not valid Turtle. The form then stays as it was.
function useLastForm(reading: FormReading) {
  const [last, setLast] = useState<Form>();
  if (reading.status === "read" && reading.form !== last) setLast(reading.form);
  return reading.status === "read" ? reading.form : last;
}

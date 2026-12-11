# Ontoforms

A playground to learn how to build forms from an ontology. Each lab is a short exercise, from the simplest construct
to bigger ones: a made-up ordinance (the spec), the knowledge model that Claude wrote from it (Turtle, SHACL), and the
form that the model makes. Change the model, and the form follows.

The domains come from [`eligibility/`](../eligibility/): the other parent's allowance, the vested benefit in cash,
the parental allowance and pension money for a home. The ordinances are made up for the labs and are not the law.

## The playground

The header chooses the lab (the address keeps it: `#types`). On the left, the lab in tabs:

| Tab     | What it shows                                                                                  |
| ------- | ---------------------------------------------------------------------------------------------- |
| Fields  | The fields of the form: the property shapes of the model, in an editor. The learner edits them |
| Spec    | The ordinance, as a human wrote it. The model was written from it                              |
| Model   | The whole model, with the fields marked                                                        |
| To spec | The model written back as an ordinance, by a program: the same shape for every article         |
| Lab     | What to do in the lab                                                                          |

On the right, the form, rendered by JSON Forms, and the answers as data. Every edit of Fields changes it; while the
Turtle is invalid, the form stays as it was and the error names the line in Fields.

The parts of Spec, To spec and Lab that are about a field link to it: a click opens Fields at its property shape and
marks the field in the form. With Find in model on, a click on a field of the form does the same.

## The labs

| Lab           | Construct                                                                        | Domain                       |
| ------------- | -------------------------------------------------------------------------------- | ---------------------------- |
| 1 Types       | `sh:datatype`: the type of the answer chooses the widget                         | The other parent's allowance |
| 2 Constraints | `sh:minCount`, `sh:minInclusive`, `sh:maxLength`, `sh:pattern`, `sh:description` | The vested benefit in cash   |
| 3 Choices     | `sh:in`: choices as resources with labels                                        | The parental allowance       |
| 4 Groups      | `sh:PropertyGroup`, `sh:group`, `sh:order`                                       | Pension money for a home     |

Each lab is a folder in `src/labs/`: `spec.md`, `model.ttl` and `lab.md`. In `model.ttl`, the lines between
`# >>> fields` and `# <<< fields` are the part that Fields shows. The texts link to a field by its key, the local name
of its `sh:path`: `[the date of birth](field:birthDate)`. A test checks that each model reads without problems and
that its texts link to the fields of its form.

## The code

Each folder of `src/` is a module with one concern. The arrows are the only imports between them:

```
main.tsx ──▶ playground ──▶ labs        the texts and models of the labs (no imports)
                 │     ├──▶ source      the Turtle as text: the fields part, where a field is (no imports)
                 │     ├──▶ document    a text with links to fields, and its markup (no imports)
                 │     ├──▶ prose ──────▶ form, document
                 │     ├──▶ jsonforms ──▶ form
                 │     └──▶ form ───────▶ rdf ──▶ Oxigraph
```

| Module        | Concern                                                                                                                                                            | Knows                                    |
| ------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------- |
| `rdf/`        | Parse Turtle and query it                                                                                                                                          | Oxigraph (WebAssembly), nothing of forms |
| `form/`       | Read the form of a model: the node shape, its fields, their types, limits, choices, groups and sources. It reports what it does not understand and works around it | SHACL, PROV-O                            |
| `jsonforms/`  | The form as a JSON Schema and a UI schema; which answers and errors to keep                                                                                        | JSON Schema, nothing of RDF              |
| `prose/`      | The form written back as an ordinance (To spec)                                                                                                                    | The form, nothing of RDF                 |
| `document/`   | A text with links to fields, and the markup of the labs' texts                                                                                                     | Nothing else                             |
| `source/`     | The Turtle of a model as text: cut out the fields, find a field, translate the parser's line numbers                                                               | Nothing else                             |
| `labs/`       | The labs                                                                                                                                                           | Nothing else                             |
| `playground/` | The React app: state, layout, the editor (CodeMirror), the form (JSON Forms)                                                                                       | All of the above                         |

Only `playground/` knows React; only `rdf/` knows Oxigraph. The form model (`form/form.ts`) is the seam: the
readers make it, the renderers and the writer use it.

## Commands

Needs Node 24 (`.tool-versions`).

```
npm install
npm run dev     # http://localhost:3530/
npm run lint    # format check, lint and type check (vp check)
npm test        # unit tests (vp test)
npm run build   # static site in dist/
npm start       # serve the build
```

The toolchain is [Vite+](https://viteplus.dev/): one dev dependency, `vite-plus`, and one file, `vite.config.ts`,
for the dev server, the build, the tests, the linter and the formatter. JSX needs no plugin: Vite compiles it.

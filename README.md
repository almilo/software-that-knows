# Software that knows

Companion code for the series
[Software that knows](https://almilo.com/blog/software-that-knows-the-hypothesis/) on almilo.com.
Each folder is one self-contained demo.

| Demo | What it shows |
| --- | --- |
| [`imci-fever/`](imci-fever/) | A knowledge model of the fever part of WHO's IMCI guidance, and an app generated from it |
| [`cloud-architecture/`](cloud-architecture/) | A diagram that compares architecture styles, and its author's heuristics, as an ontology; an app that recommends a style for a team, asking only the questions that matter |
| [`choices/`](choices/) | One generic decision app with two domains: the architecture styles of `cloud-architecture/`, and a decision tree for ChatGPT models; the checks that find gaps and conflicts in a model |
| [`ontoforms/`](ontoforms/) | A playground with labs to learn how to build forms from an ontology: edit the SHACL shapes, and the form, rendered by JSON Forms, follows |
| [`eligibility/`](eligibility/) | A generic wizard for applications under a law or an ordinance: knowledge models with their rules as SPARQL and their texts in several languages, run by three stacks (React + Bun in the browser, Vaadin + Spring Boot, Spring Boot + Flowable) that shared test cases check against each other. Three domains: the early withdrawal of pension money for a home (BVG Art. 30a–30g, WEFV), the vested benefit in cash (FZG) and the maternity and other parent's allowance (EOG); the first two share modules of knowledge |
| [`app-model/`](app-model/) | A knowledge model as the master of an application: an agent extracts it from a source, then people review it and make each change there. It generates the application and a readable spec, gives the expected results of the tests, and shows each guess to the person who must decide it. The sources of the examples are public specifications |

> **Demonstrations only.** `imci-fever` is not a medical device: do not use it to assess or treat anyone.
> `eligibility` is not legal or financial advice.

## Licences

This repository has three licences, and some files that are not licensed. [`REUSE.toml`](REUSE.toml) says which covers each file.

| What | Licence |
| --- | --- |
| Code and documentation | [MIT](LICENSES/MIT.txt) |
| The IMCI knowledge model (`imci-fever/ontology/`) and the files generated from it or extracted from the DAK (`imci-fever/generated/`, `imci-fever/source/`) | [CC BY-NC-SA 3.0 IGO](LICENSES/CC-BY-NC-SA-3.0-IGO.txt) |
| The Pet Clinic domain (`app-model/domains/pet-clinic/`), which quotes and adapts the [Pet Clinic of the AI Unified Process](https://github.com/AI-Unified-Process/petclinic) | [Apache 2.0](LICENSES/Apache-2.0.txt) |
| The ontologies extracted from Alok Sharan's diagrams, and the generated files that hold their content (`cloud-architecture/`, `choices/`) | [Not licensed](LICENSES/LicenseRef-NotLicensed.txt): all rights stay with its author |
| The knowledge models of `eligibility` (`eligibility/knowledge/`), the files generated from them (`eligibility/react-bun/domains/*/generated/`) and the shared test cases (`eligibility/conformance/`) | [MIT](LICENSES/MIT.txt): Swiss laws and ordinances are not protected by copyright (URG Art. 5) |

The IMCI knowledge model is adapted from the
[WHO Digital adaptation kit for child health (0–59 months) in humanitarian emergencies](https://www.who.int/publications/i/item/9789240089907)
(World Health Organization, 2024), licensed under CC BY-NC-SA 3.0 IGO. **This adaptation was not
created by the World Health Organization (WHO). WHO is not responsible for the content or accuracy
of this adaptation.** No endorsement by WHO is implied.

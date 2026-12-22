# A knowledge model in Spec-Driven Development

In Spec-Driven Development (SDD), people maintain a specification, and an agent writes the code from it. Here, people
maintain a **knowledge model** instead: an ontology that says formally what the application must do.

1. **Extract.** An agent writes the knowledge model from the sources that exist: a specification, an ordinance, an internal
   guideline, or the source code of an existing application. Each part names its source.
2. **Work on the knowledge model.** People review it, decide what the sources leave open, and make each change there. After the
   extraction, the knowledge model is the master, not the sources.
3. **Generate.** The application and the expected results come from the knowledge model. If people need it, a readable text can come from
   it too, for instance a spec in plain language.

```mermaid
flowchart LR
  subgraph sources["Sources of any type"]
    spec["Specification"]
    law["Ordinance or guideline"]
    code["Existing source code"]
  end
  sources -- "an agent extracts;<br>each part names its source" --> model["Knowledge model<br>(the master)"]
  people["People, with agents"] -- "review, decide, change" --> model
  model -- generator --> app["Application"]
  model -- "reference engine" --> results["Expected results"]
  model -- "text generator" --> text["Generated spec<br>(optional, to read)"]
  app -. "same results?" .-> results
```

**The generated spec is optional.** It shows that a knowledge model can be made readable when somebody needs that. In this demo, the
workbench also uses it to check the extraction. The application does not depend on it.

**What stays in sync, and how.** Nobody edits the generated spec: after a change of the knowledge model, it can be generated again.
When a source changes, for example an ordinance, an agent interprets the new version and updates the knowledge model, and people
review the change. The provenance in the knowledge model says which source each part comes from. The knowledge model is in Git, so
its history shows what changed in each version, and the sources of that version.

**Start with the example:** the [Domains](#domains) below. Each one has its own short review.

## What this demo shows, and what it does not

It shows that this way of working is possible: a markdown specification can become a knowledge model, people can review it, and it can
generate the application and a readable spec. It is one possible implementation.

It does not show these parts:

- **Other types of sources.** The examples in this folder start from specifications in markdown, with some details from the code.
  The knowledge models of [`eligibility/`](../eligibility/) come from laws and ordinances.
- **A new version of a source.** The examples quote their documents at one fixed version.
- **Changes in the workbench.** People confirm an item, ask a question or request a change there. The change itself is made in the files of the
  knowledge model.
- **A decision that replaces a source.** If people change a rule on purpose, the comparison with the original spec shows a
  difference. The vocabulary has no term yet that says "this decision replaces the source".

## What the knowledge model adds

| In the process | With a markdown specification | With a knowledge model |
| --- | --- | --- |
| Where people work | In the markdown | In the knowledge model. The markdown is one possible source of it |
| Entities, rules, access rights | Text. Each agent and each reader interprets it | Statements with one meaning. A program can check them and run them |
| From specification to code | An agent writes each layer. A person reviews the code | A generator writes each layer, the same each time. A person reviews the knowledge model once |
| Guesses | In the text or in the code; easy to miss | Each one is an item with a state, linked to every rule that depends on it |
| Traceability | References by id between documents, code and tests | Links from each statement to its source, which a program can follow in both directions |
| Tests | An agent writes them from the text | The knowledge model also gives the expected results, for any technology |
| Change of a rule | Change the text, then let the agent adapt code and tests | Change the knowledge model, then generate the code, the expected results and the spec again. Only the affected items need a new review |

**What it costs:** a language to learn (RDF, SHACL, SPARQL), a knowledge model to maintain in place of a specification,
and a generator for each technology. The generators write only what the vocabulary can say; for
another part of a knowledge model they stop and name it.

**Why the size of a generator is not the measure.** Agents write code quickly, also the code of these generators. And many
applications are built again anyway, in a migration or a modernisation. The hard part is then to find out what the application must
do, and to show that the new one does it. A knowledge model keeps the first, and its expected results check the second. The
[second technology](domains/book-library/README.md#the-same-knowledge-model-on-a-second-technology) for the Book Library is a small
test of this. What people spend on the review matters more, and nobody has measured it here yet.

## How to read a knowledge model

A knowledge model uses the terms of two glossaries:

- The **domain glossary** says what the terms of the domain mean: owner, pet, birth date.
- The **modeling glossary** says what the application does because of each term in the knowledge model: `app:notAfter`, `app:column`.
  These terms are the same for every domain.

One example, from the Pet Clinic:

| | |
| --- | --- |
| The source, here a specification | "A pet's date of birth is always recorded, and it lies on or before today." |
| The knowledge model | `sh:path pc:birthDate ; app:notAfter app:today ; sh:message "invalid date"@en` |
| The generated spec | "An entered «Birth Date» is not after the day of the action." |
| The application | It refuses the date of tomorrow, and shows "invalid date" at the field |

The terms of the modeling glossary are in six categories:

| Category | Question | Some of the terms |
| --- | --- | --- |
| **Data** | What is stored, and which values are correct? | `app:Entity`, `app:unique`, `app:notAfter`, and SHACL: `sh:minCount`, `sh:maxLength` |
| **Access** | Who may do it or see it? | `app:Role`, `app:actor`, `app:readableBy` |
| **Actions** | What can a person do? | `app:Action`, `app:input`, `app:effect` |
| **Presentation** | What does a person see? | `app:View`, `app:Details`, `app:column`, `app:orderBy` |
| **Outcome** | What happens next? | `app:confirmation`, `app:next`, `app:cancel` |
| **Provenance** | Where does it come from, and who decided it? | `app:Source`, `app:Interpretation`, `app:laterRelease` |

The workbench has both in its section **Glossaries**. Each term of the modeling glossary has an example from the knowledge model: a
statement, and the sentence that it leads to. If the meaning leaves something out, **Exact rule** below it has the details. In the view **Knowledge model**, pointing at a term also shows its explanation. A
person who knows the domain does not need this glossary: the review compares the original spec with the generated spec, both in
plain language. All the terms are in [`app.ttl`](core/vocabulary/app.ttl).

## The review is the acceptance

The tests show that an application works. They cannot show that it is the right one. "A guess in a
specification is worse than a gap, because nobody sees it"
([More Software Factories Won't Fix the Real Bottleneck](https://martinelli.ch/more-software-factories-wont-fix-the-real-bottleneck/)).
Only the business stakeholders can accept it. For that, a person reviews every item:

- the **requirements**, each with its source and with examples to repeat in the application
- the **assumptions** that a source makes only for now
- the **decisions** that the agent or the generator had to make so that the application can run, with the other possible answers.

This review is the acceptance. It stays at the level of these items, so nobody has to
read the code or the statements of the knowledge model for it. The stakeholders confirm an item, ask a question or request a change. The result is in Git, beside the knowledge model. If the content
of an item changes, that item needs a new review; the others stay confirmed.

## Domains

| Domain | Technology | Review |
| --- | --- | --- |
| Book Library: the example of the AI Unified Process tutorial, release 1.0 | Spring Boot, Vaadin, jOOQ, PostgreSQL (the tutorial's) | [Start here](domains/book-library/README.md) |
| The same, from the same knowledge model | React, Bun, PostgreSQL | [Second technology](domains/book-library/README.md#the-same-knowledge-model-on-a-second-technology) |
| Pet Clinic: five use cases of the Pet Clinic of the AI Unified Process, with forms and without sign-in | Spring Boot, Vaadin, jOOQ, PostgreSQL | [Second domain](domains/pet-clinic/README.md) |

## Folders

```
app-model/
├── core/           knows no domain and no technology
│   ├── vocabulary/   the terms that every knowledge model uses: app.ttl, scenario.ttl
│   ├── engine/       the reference engine and the checks of a knowledge model
│   ├── review/       the workbench: the page of the review
│   ├── relational/   the knowledge model as tables and SQL
│   ├── fixture/       a small knowledge model with neutral names, for the tests
│   └── fixture-forms/ the same for forms, without sign-in
├── stacks/         one generator for each technology, and the runtime of react-bun; knows no domain
├── domains/        one knowledge model for each domain; targets/<stack>/ joins it with a technology
└── review.sh       the steps of a review: ./review.sh help
```

A test searches the core and the stacks for the terms of every domain (`NoDomainTest`).

The generators do not write these parts yet: forms in an application with sign-in, forms that change or delete a row,
values that a person can leave empty, properties with more than one value, columns with a decimal or a yes/no value,
calculated values other than a count, a difference with a count or a joined text, and rules that compare a row with rows
that it has no link to. The generator of `react-bun` writes no forms.

To build and test the core and the generators: `mvn test` in this folder, with a JDK 25. To test the runtime of `react-bun`
without a domain: `stacks/react-bun/test.sh`, which also needs Bun and Docker.

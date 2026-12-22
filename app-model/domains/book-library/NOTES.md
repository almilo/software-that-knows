# Notes on the Book Library knowledge model

Details for a reader who wants to know more than the [review](README.md). Each section stands alone.

- [The knowledge model and the documents of the tutorial](#the-knowledge-model-and-the-documents-of-the-tutorial)
- [What the sources do not decide](#what-the-sources-do-not-decide)
- [From a rule to the person who confirmed it](#from-a-rule-to-the-person-who-confirmed-it)
- [The generated spec](#the-generated-spec)
- [The reference engine and the scenarios](#the-reference-engine-and-the-scenarios)
- [The generated application](#the-generated-application)
- [Open questions](#open-questions)

## The knowledge model and the documents of the tutorial

| Tutorial artifact | In the knowledge model |
| --- | --- |
| `vision.md` | An input of the extraction. Its sentences are quoted (`app:Source`), and each part of the knowledge model names the ones it comes from |
| `requirements.md` (FR, NFR, constraints) | Each requirement is an `app:Requirement` with its text. A functional requirement is named by the parts that do it. A requirement that is not knowledge of the application (Java version, Docker, the first screen) is marked `app:outsideTheModel`, with the reason |
| `glossary.md` | `rdfs:label` and `rdfs:comment` of each entity, state and role |
| `entity_model.md` (ER diagram, attributes, validation) | One SHACL shape for each entity: attributes, relations, lengths, patterns, unique values |
| `use_cases.puml` | `app:UseCase`, with its view, its actions and their actors |
| `use_cases/UC-*.md`: flows, business rules, messages | Invariants (SHACL-SPARQL) with the message of the use case, preconditions (`app:precondition`), effects (SPARQL Update), confirmations (`app:confirmation`), the texts of an empty list (`app:emptyText`, `app:noMatchText`) |
| `open_questions.md` | Each answer is a source of the parts that it decides. An answer that is only assumed is an `app:Assumption` |
| `R__uc00*_test_data.sql`, `UC00*Test.java` | `tutorial-data.ttl` and the scenarios of the reference engine: the same data, and the same expectations, test by test |

To build an application, agents need a clean data model, explicit business rules and clear access rules, down to the row.
The knowledge model has all three:

| What agents need | In the knowledge model |
| --- | --- |
| A semantically clean data model | Entities and their shapes, names from the vocabulary of the source, each part with its source |
| Explicit business rules | Derived values (`availableCopies`), states (a loan is active or returned), invariants, refusals: SPARQL, which a generator writes as SQL |
| Access rules down to row level | `app:readableBy` on each entity: "a member reads a loan when it is theirs". Every view follows it |

A rule is there once, with its meaning. "All copies of this book are on loan" is one invariant: it refuses to lend the last copy
twice, and to lower the copies of a book below its active loans. The tutorial's finished application (branch `complete`) has it in three
places in its code: two triggers and a check in the borrow service.

Of the 35 requirements, 11 are in the knowledge model. 14 are about the technology, the build or the process
(`app:outsideTheModel`, with the reason). 10 belong to UC-004 to UC-007 (`app:laterRelease`). `ModelChecks` checks
that no requirement is without one of these, and that each part of the knowledge model names its source.

## What the sources do not decide

- **Assumptions of the specification.** `open_questions.md` has nine questions about this release with the status "Open" and an
  "Assumed" answer. The release has an acceptance protocol, which is closed with the result "Pass": it checks two journeys
  through the application (TC-001 and TC-002). It does not decide these questions.
- **Interpretations.** The knowledge model had to decide three details: the place of letters with an accent in the alphabetical order, the format of
  dates and times, and the order of the active loans.
- **Open point.** The knowledge model does not decide if a search finds an ISBN that is typed with hyphens.

The workbench shows them all, with the other possible answers.

## From a rule to the person who confirmed it

Each part of the knowledge model names the items that it comes from (`prov:wasDerivedFrom`), and each result of the acceptance names its
item (`app:about`). So one query over the knowledge model and [`model/acceptance.ttl`](model/acceptance.ttl) goes from a part of the knowledge model to the
results:

```sparql
SELECT ?item ?answer ?by ?on ?why WHERE {
  lib:SearchCatalog prov:wasDerivedFrom ?item .
  ?a app:about ?item ; app:answer ?answer ; app:on ?on .
  OPTIONAL { ?a app:by ?by } OPTIONAL { ?a rdfs:comment ?why }
}
```

The file has the last result for each item (Git has the earlier ones), the reason is optional, and nobody checks the name that a
person types. Three items were confirmed on 2026-12-20, before the workbench existed; they have no name.

## The generated spec

The view "Spec" of the workbench writes its text from the structure of the knowledge model only, never from a comment in it: a comment would
only repeat the original. Each sentence has links to its sources and to the statements that it was written from.

- An action names only the rules that it can break. Borrow can break three, Return one.
- The domain glossary has a definition for each term, also written from the structure.
- "Open findings" lists what does not fit: quotes that are not word for word in their document, sentences without a source, passages
  that no sentence uses, and parts of the knowledge model that the generator cannot write as text.

## The reference engine and the scenarios

The engine (Java and Apache Jena) gives the vocabulary its meaning. It derives states and values, checks the rules, does an action
completely or not at all, and reads a view with the access rights of the account. It is slow on purpose: it derives everything again
for each call.

A scenario is a list of steps on the test data: an account opens a view or does an action. The 23 scenarios in
[`model/scenarios.ttl`](model/scenarios.ttl) repeat the tutorial's tests, and [`model/scenarios.expected.txt`](model/scenarios.expected.txt) has the
results. The engine must give them, and `ModelScenariosTest`, a generated test, does the same steps on the services of the generated
application. The second technology uses the same scenarios.

The scenarios do not check the titles of the columns and the texts of an empty list; the tutorial's tests do.

## The generated application

[`targets/spring-vaadin/build.sh`](targets/spring-vaadin/build.sh) starts from the tutorial's starter project, adds the generated code, then takes the
tests, the test data and the `pom.xml` of the finished application, unchanged. It takes no other code from it. The 56 tests without a
browser are 31 of the tutorial, 2 of our own for actions at the same time, and the 23 scenarios. With a browser, 14 more tests of the
tutorial run.

| From the knowledge model | Generated |
| --- | --- |
| Entities, property shapes | Tables, keys, references, NOT NULL, lengths, patterns, ranges, unique values |
| Invariants (SHACL-SPARQL) that read one row | CHECK constraints, translated from SPARQL (the ISBN check digit; returned after borrowed) |
| Derived values (SHACL rule) | One SQL view for each entity, translated from SPARQL (`book_derived.available_copies`) |
| `app:collation app:unicodeRoot` | Two ICU collations; the order of the view uses them |
| The view: columns, search, order, texts, roles | Row type, repository, query service, Vaadin view with `@RolesAllowed` |
| An action: actors, target, state, precondition, effect, confirmation | A service with one transaction: role; target readable and in its state, else not found; precondition; the effect (SPARQL Update as SQL INSERT or UPDATE); the invariants; the confirmation with values from the database |
| A view of an entity in a state, with `app:readableBy` conditions on the account | The state and the access as SQL conditions of the repository, with the role and the account of `CurrentUser` |
| A column through other entities (`( lib:book lib:title )`) | A subquery for the value, translated from the SPARQL path |
| `app:dateTimePattern` | The format of the date columns |
| An action of a row | A button for the selected row, shown to the roles of the action; its confirmation or the message of the broken invariant |
| Every action | One SERIALIZABLE transaction, run again after a serialization failure: the invariants hold also for actions at the same time |
| Invariants that read other rows, with `{?name}` in the message | Queries of violations (with GROUP BY and HAVING for the loan limit), checked after the effect: all or nothing |

The generator translates the subset of SPARQL that [`app.ttl`](../../core/vocabulary/app.ttl) allows. For anything else, and for each part of a
knowledge model that it cannot write, it stops with "Unsupported".

[`targets/spring-vaadin/mapping.ttl`](targets/spring-vaadin/mapping.ttl) has eight statements that are not knowledge of the domain, such as the Java package and the table
`app_user` of the starter. [`targets/spring-vaadin/generated/`](targets/spring-vaadin/generated/) is a copy of the generated files. `./review.sh book-library/spring-vaadin slice` fails if the
copy is old; `./review.sh book-library/spring-vaadin snapshot` updates it.

**Actions at the same time.** The finished application locks the rows of the member and of the book, separately for each rule. The generator has one
solution for all rules: a SERIALIZABLE transaction that starts again after a conflict. `ConcurrentActionsTest` starts two borrows at the same
time, 20 times for the last copy and 20 times for a member with four loans.

**The second technology.** On React and Bun, the generator writes no code for a view or an action. It writes them as typed data
([`application.ts`](targets/react-bun/generated/src/generated/application.ts)): texts, columns, roles, and the SQL of each step. A fixed
[runtime](../../stacks/react-bun/runtime/), which knows no domain, shows the views and does the actions in the same sequence as above. The
core translates the SPARQL for both technologies.

**What the tests found.** The knowledge model had the column "Available copies"; UC-001 writes "Available Copies". The engine did not see this
error, the tutorial's test did.

## Open questions

- The mapping to a database (table and column names, keys, types) is not knowledge of the domain.
  Is it a convention of the generator, or a separate mapping knowledge model?
- The SPARQL of rules and refusals keeps to a subset that SQL can do (see `app.ttl`). The generator
  must reject what is outside it.
- When the knowledge model changes after a migration was applied, the generator must write a new migration
  from the difference.

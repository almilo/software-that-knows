# Notes on the Book Library model

The details behind [README.md](README.md): how the model replaces the tutorial's documents, what it
takes from the finished application, the reference engine, and how the generators work.

## The model replaces the markdown artifacts

| Tutorial artifact | In the model |
| --- | --- |
| `vision.md` | Stays the source. Its sentences are quoted (`app:Source`), and each part of the model names the ones it comes from |
| `requirements.md` (FR, NFR, constraints) | Each requirement is an `app:Requirement` with its text. A functional requirement is named by the parts that do it. A requirement that is not knowledge of the application (Java version, Docker, the first screen) is marked `app:outsideTheModel`, with the reason |
| `glossary.md` | `rdfs:label` and `rdfs:comment` of each entity, state and role |
| `entity_model.md` (ER diagram, attributes, validation) | One SHACL shape for each entity: attributes, relations, lengths, patterns, unique values |
| `use_cases.puml` | `app:UseCase`, with its view, its actions and their actors |
| `use_cases/UC-*.md`: flows, business rules, messages | Invariants (SHACL-SPARQL) with the message of the use case, preconditions (`app:precondition`), effects (SPARQL Update), confirmations (`app:confirmation`), the texts of an empty list (`app:emptyText`, `app:noMatchText`) |
| `open_questions.md` | Its answers are sources of the parts they decide. What it leaves open is an `app:Interpretation` (decided here, for a person to accept) or an `app:OpenPoint` (not decided) |
| `R__uc00*_test_data.sql`, `UC00*Test.java` | `tutorial-data.ttl` and the scenarios of the reference engine: the same data, and the same expectations, test by test |

And the three points of the claim:

| The claim asks for | In the model |
| --- | --- |
| A semantically clean data model | Entities and their shapes, names from the vocabulary of the source, each part with its source |
| Explicit business rules | Derived values (`availableCopies`), states (a loan is active or returned), invariants, refusals: SPARQL, which a generator writes as SQL |
| Access rules down to row level | `app:readableBy` on each entity: "a member reads a loan when it is theirs". Every view follows it |

A rule is stated once, with its meaning. "Every copy of this book is on loan" is one invariant. It
refuses borrowing the last copy twice, and lowering the copies of a book below its active loans.
The tutorial's finished application (branch `complete`) has the same rule in its entity model, and
in its migration as two triggers and a check in the borrow service: three places in code for one
rule.

## The decisions of the tutorial

The finished application decides what the vision leaves open. The model takes each decision, with
the requirement, use case or answer to an open question as its source:

- At most five active loans for each member; one copy of a book at a time; 1 to 999 copies; an ISBN
  of 13 digits with a valid check digit; lengths of texts as in the migration.
- The loan of another member, and a returned loan, are "not found" (`app:inState` and access to
  rows); an account without a member record is an error, not a flow (OQ-017, `app:precondition`).
- No loan period.
- The search trims the term, ignores case and matches a part of the title, the author or the ISBN;
  the catalog is sorted by title, author and ISBN.
- The messages of the use cases: "You borrowed The Pragmatic Programmer.", "All copies of
  Domain-Driven Design are on loan.", "You have five books at home. Return one before you borrow
  another.", and the others.

## What is not in the sources

Where even the finished application does not decide, the model says so:

- **Interpretations** (decided here; a person accepts or replaces each): the alphabetical order is
  the Unicode root collation; dates and times are shown as `yyyy-MM-dd HH:mm`.
- **Open point** (not decided): an ISBN typed with hyphens in the search.

Of the 35 requirements, 11 are in the model. 14 are marked outside it (`app:outsideTheModel`): they
are about the stack, the build or the process, not the application. 10 belong to UC-004 to UC-007,
after release 1.0 (`app:laterRelease`): they stay in the catalog with their text, and no part
realizes them. `ModelChecksTest` checks that each part names its source, that every requirement is
in the model or marked (never both), and that every interpretation is used.

One thing of the finished application is not in the model yet:

- **The order of rows with the same values.** Its return view sorts by the borrow date, then by the
  id of the loan. The model does not order by an id.

## The reference engine

It gives the vocabulary its meaning: it derives the states and values, checks the invariants, does
an action in one transaction (role; target found, readable and in the right state; preconditions;
effect; invariants: all or nothing; confirmation) and reads a view (access to rows, search, order,
columns, the text of an empty list). It is slow on purpose: it derives everything again for
each call. The generated stacks must decide as it does: it is the oracle of their tests.

```
./review.sh model
```

70 tests. 42 are of the Book Library: the scenarios of UC-001 to UC-003 on the tutorial's test
data (one for each test of the finished application, with its name and expectation), the checks of
the 23 scenarios, the checks of the model, the determinism of the generator, and the claim that the
core and the stacks know no domain (a search of their code for the words of every domain finds
nothing). 28 are of the core and the stack on the fixture of the core, without a domain.

## The generated slices: UC-001 Search Catalog, UC-002 Borrow Book, UC-003 Return Book

[`targets/spring-vaadin/build.sh`](targets/spring-vaadin/build.sh) builds use cases from the model on the tutorial's
starter project and runs the tutorial's own tests on them:

1. A clean checkout of the starter (branch `main`, pinned).
2. The generators (`core/relational/` and `stacks/spring-vaadin/generator/`) write the migration of all
   entities and the Java of the views and actions of the use cases: row type, filter, jOOQ
   repository, services, Vaadin view.
3. From the finished application (branch `complete`, pinned), **unchanged**: the tests of those use
   cases, their test data, the test annotations, its architecture tests and its `pom.xml`. Not its
   code. With `--browser`, also its browser tests and journey tests.
4. Our own tests from [`targets/spring-vaadin/tests/`](targets/spring-vaadin/tests/).
5. `./mvnw test` (with `--browser`: `./mvnw verify`).

Result for UC-001 to UC-003: **33 of 33 pass**: 18 tests of UC-001, 4 of UC-002, 4 of UC-003, the
4 architecture tests and the test-layer test of the finished application, and 2 tests of our own
for concurrency. UC-003 passed on the first run.

With `--browser`, the tutorial's browser tests in Chromium (Playwright) also run: **14 of 14 pass**, on the
first run: `UC001SearchCatalogIT` (6), `UC002BorrowBookIT` (4), `UC003ReturnBookIT` (2), and the
journey tests `TC001BookReturnedIT` and `TC002NoLoanIT`, which go through UC-001 to UC-003 as one
member. So all 45 tests of the finished application pass on the generated code, unchanged. A check
that they depend on the model (`./review.sh mutate`): with the loan limit changed from 5 to 6 in a
copy of the model, the tutorial's test of the limit fails.

```
./review.sh slice      # or: ./review.sh browser
```

What the generators do:

| From the model | Generated |
| --- | --- |
| Entities, property shapes | Tables, keys, references, NOT NULL, lengths, patterns, ranges, unique values |
| Invariants (SHACL-SPARQL) that read one row | CHECK constraints, translated from SPARQL (the ISBN check digit; returned after borrowed) |
| Derived values (SHACL rule) | One SQL view for each entity, translated from SPARQL (`book_derived.available_copies`) |
| `app:collation app:unicodeRoot` | Two ICU collations; the order of the view uses them |
| The view: columns, search, order, texts, roles | Row type, filter, repository, service, Vaadin view with `@RolesAllowed` |
| An action: actors, target, state, precondition, effect, confirmation | A service with one transaction: role; target readable and in its state, else not found; precondition; the effect (SPARQL Update as SQL INSERT or UPDATE); the invariants; the confirmation with values from the database |
| A view of an entity in a state, with `app:readableBy` conditions on the account | The state and the access as SQL conditions of the repository, with the role and the account of `CurrentUser` |
| A column through other entities (`( lib:book lib:title )`) | A subquery for the value, translated from the SPARQL path |
| `app:dateTimePattern` | The format of the date columns |
| An action of a row | A button for the selected row, shown to the roles of the action; its confirmation or the message of the broken invariant |
| Every action | One SERIALIZABLE transaction, run again after a serialization failure: the invariants hold also for actions at the same time |
| Invariants that read other rows, with `{?name}` in the message | Queries of violations (with GROUP BY and HAVING for the loan limit), checked after the effect: all or nothing |

The translation from SPARQL to SQL works on the algebra of Jena, for the subset that `app.ttl`
allows. Outside it, the generator stops with "Unsupported": it does not write SQL with another
meaning.

[`targets/spring-vaadin/mapping.ttl`](targets/spring-vaadin/mapping.ttl) holds what neither the model nor the
conventions give: the Java package and the sequence start of the starter, and its table `app_user`
(two names), and the Java names of the return view of the tutorial's tests (`ReturnBookView`, `ActiveLoan`).
Eight statements: the eighth, `map:signIn`, says by which property the starter signs an account in; only the test of the scenarios uses it.

A copy of the generated files of the last run is in [`targets/spring-vaadin/generated/`](targets/spring-vaadin/generated/), to read
them without a build. `./review.sh slice` fails if it differs from what the generators write now;
`./review.sh snapshot` updates it.

Concurrency. The finished application locks the rows of the member and of the book in its service,
and its triggers lock the book again: rules written for each invariant. The generator has one rule
for all invariants: an action runs in a SERIALIZABLE transaction, and PostgreSQL refuses one of two
actions whose result would differ from one after the other; that action runs again from the start.
Our test [`ConcurrentActionsTest`](targets/spring-vaadin/tests/) starts two borrows at the same time, 20 times for
the last copy of a book and 20 times for a member with four loans. Before the change it failed in
the first round of each race (two loans of the last copy; six loans of one member); after it, it
passed in four runs. The cost: the invariants are checked on all rows, so actions at the same time
often conflict and run again. It is correct, not fast.

Not generated yet, and named as such: a view without a search field still has the code of the
search; it is not used.

What this does not prove: the conventions for names (`SearchCatalogView`, `BookListItem`,
`catalog-grid`, the caption "Search", the route) were chosen after reading the tutorial's tests. For UC-003 two
facts came from the finished application, not from a document: the Java names, and the date format
`yyyy-MM-dd HH:mm`. The model records the date format as an interpretation whose source is the tutorial's
`ReturnBookView.java`. Other names would be entries in the mapping file. The test found one error of the model: the column is
"Available Copies", as UC-001 writes it, not "Available copies"; the reference engine did not see
it, the test did.

## The scenarios: the engine as the oracle of a stack

The tutorial's tests can check only the tutorial's stack: they are in Java and use the Vaadin components. A second stack
(another language, another database) needs other expected results that we did not write by hand.
The reference engine gives them.

- [`core/vocabulary/scenario.ttl`](../../core/vocabulary/scenario.ttl): a vocabulary without a domain. A scenario is a
  list of steps on the test data; a step is one account that does an action on a target, or opens a
  view with a search text. A resource with `sc:givenFor` is added to the data of one scenario only.
- [`model/scenarios.ttl`](model/scenarios.ttl): 23 scenarios for
  UC-001 to UC-003. Each names the tests of the tutorial that it repeats (`sc:basedOn`). A scenario has no
  expected result.
- `Scenarios` runs the steps on the engine. `ScenariosTest` checks that each scenario runs, that its
  given data keeps the invariants, and that each test it names is also a test of the engine (in
  `BookLibraryModelTest`, against the expectation there).
- `ScenarioTestGenerator` writes `ModelScenariosTest` for the tutorial's stack: the same steps on
  the generated services and queries, with the results of the engine as the expected results. It
  signs each account in, inserts the given data, and puts the stored data back after each scenario.
  It knows no domain; the test it writes does.

How the results are compared:

| The engine gives | The stack must give |
| --- | --- |
| The rows of a view, with the text of each column | The rows of the query, in the same order, with the same texts (the id left out; a date and time as `yyyy-MM-ddTHH:mm:ss`) |
| The time `$now` of an action, in a row | A time that the stack wrote during the test (`{now}`) |
| DONE, with the confirmation | The same text from the service |
| REFUSED or INVALID, with the messages | `ActionRefusedException` with one of the messages (the stack stops at the first broken invariant) |
| Denied, not found, precondition false | `AccessDeniedException`, `NotFoundException`, `PreconditionFailedException` |

Result: **23 of 23 pass** on the generated code, on the first run. That they compare the stack with
the engine (`./review.sh oracle`): with the loan limit changed from 5 to 6 in the generated Java
only, the scenario of the limit fails. (`./review.sh mutate` changes the model instead: then the
engine and the stack change together, and only the tutorial's test fails.)

What the scenarios do not check: the columns and the texts of a view (they are in the Vaadin view;
the tutorial's tests check them), and UC001's empty catalog (a step cannot remove data). For a second stack,
a generator writes its test from the same scenarios; only that generator is new.

## Open questions

- The mapping to a database (table and column names, keys, types) is not knowledge of the domain.
  Is it a convention of the generator, or a separate mapping model?
- The SPARQL of rules and refusals keeps to a subset that SQL can do (see `app.ttl`). The generator
  must reject what is outside it.
- When the model changes after a migration was applied, the generator must write a new migration
  from the difference.

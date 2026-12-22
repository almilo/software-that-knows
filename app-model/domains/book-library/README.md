# book-library

Is an ontology a better ground for an application than markdown specifications and a relational
data model?

The question comes from a claim by Simon Martinelli, the author of the
[AI Unified Process](https://unifiedprocess.ai) (LinkedIn, 19 December 2026). Agents need a precise
specification: "a semantically clean data model", "explicit business rules, as close to the
database as possible" and "clear access rules, down to row level". The claim concludes: "a strong
argument for relational models and for Spec-Driven Development".

The hypothesis here: the same three things, with formal semantics, in one ontology. The code of
each layer is generated from it, and can be replaced, whatever the framework.

The application is the example of the AI Unified Process tutorial, the
[Book Library](https://github.com/AI-Unified-Process/book-library): members search a catalog,
borrow and return books; a librarian manages the catalog and the members and sees the active
loans. The target stack is the tutorial's: Flyway, jOOQ, Spring Boot, Vaadin, PostgreSQL.

## The result

For the scope of the tutorial's release 1.0 (UC-001 Search Catalog, UC-002 Borrow Book, UC-003
Return Book): the model, plus generators that know no domain, give an application that passes
**all 45 tests of the tutorial's finished application, unchanged**: 31 without a browser and 14 in
a browser. The model follows the decisions of that finished application (branch `complete`, commit
`007e256`).

The reference engine is also the oracle for any stack: 23 scenarios of the model run on the engine,
and a generated test does the same steps on the generated application and compares the results. All
23 pass.

What this does not prove is in [Limits](#limits). The details are in [NOTES.md](NOTES.md).

## How to review

You need a JDK 25 (`JAVA_HOME`), Maven, git and Docker. For the browser step, Playwright downloads
Chromium itself, or uses `PLAYWRIGHT_BROWSERS_PATH`. Run the steps in the folder `app-model/`.
`./review.sh help` shows them all. Everything they write goes to `app-model/.review/book-library/`.

| # | Command | The claim it checks | What you do | What you see | Time |
| --- | --- | --- | --- | --- | --- |
| 1 | `./review.sh demo` | The generated application works | Open <http://localhost:8080>. Sign in as `dora` (password `dora`), return a book, then borrow it again from the catalog. `bob` has five books: a sixth is refused. Stop with Ctrl+C | A running application. The first time, the step generates and tests it first | 1 min the first time |
| 2 | `./review.sh prose` | The model says what the original documents say | The step opens a page. For each requirement, read the original text (left) beside the text generated from the model (right). Look for a meaning that differs, is missing, or is added | A page with the 7 requirements of release 1.0. `./review.sh prose UC-002` shows only the requirements of a use case; `./review.sh prose FR-003` only one requirement | 10 s, then your reading |
| 3 | `./review.sh decisions` | The model goes beyond the original documents only where it says so | The step opens a page. For each interpretation, decide: accept, correct, or replace. Open points stay open | 2 interpretations accepted, 1 open point | 10 s, then your reading |
| 4 | `./review.sh model` | The model is consistent, and decides the scenarios of the tutorial's tests as the tutorial does | Nothing | `PASS: 70 tests pass`: 42 of the Book Library, 28 of the core and the stack on the fixture of the core | 10 s |
| 5 | Read the generators, once | The generators know no domain | Read [`core/relational/`](../../core/relational/src/main/java/org/softwarethatknows/app/relational) and [`stacks/spring-vaadin/generator/`](../../stacks/spring-vaadin/generator/src/main/java/org/softwarethatknows/app/springvaadin). Step 4 also searches all code of the core and of the stacks for the words of every domain | No word of the Book Library in them | your reading |
| 6 | `./review.sh slice` | The generated application passes the tutorial's tests, unchanged, and decides the scenarios as the engine does | Nothing. To read the generated code, see [`targets/spring-vaadin/generated/`](targets/spring-vaadin/generated/) | `Tests run: 56, Failures: 0` (the tutorial's 31, 2 added here, the 23 scenarios), and `PASS: generated/ (the copy in Git) is equal to the generated code` | 1 min |
| 6b | `./review.sh browser` | The same in a real browser | Nothing | 56 tests, then `Tests run: 14, Failures: 0` | 3 min |
| 7 | `./review.sh mutate` | The tests pass because of the model, not by chance | Nothing. The step changes the loan limit from 5 to 6 in a copy of the model and generates again | The tests that fail, then `PASS: the original test ... fails when the model changes` | 1 min |
| 8 | `./review.sh oracle` | The scenarios find a stack that does not do what the model says | Nothing. The step changes the loan limit from 5 to 6 in the generated Java only, not in the model | `PASS: the scenario ModelScenariosTest.loan_limit_reached fails when the generated code differs from the model` | 1 min |

`./review.sh all` runs steps 2, 3, 4, 6, 7 and 8 (about 3 minutes). It does not open the pages;
at the end it shows where they are.

To change the model and see the effect: edit [`model/book-library.ttl`](model/book-library.ttl), then
run `model`, `slice` and `demo` again. If the generated code changes, `slice` says so;
`./review.sh snapshot` copies the new code to `targets/spring-vaadin/generated/`.

When a second target exists, give it first: `./review.sh book-library/spring-vaadin demo`.

## Folders

The repository separates the core (no domain, no stack), the stacks (no domain) and the domains (no
stack); see [`app-model/README.md`](../../README.md). For this review:

| Folder | What it holds |
| --- | --- |
| [`model/book-library.ttl`](model/book-library.ttl) | The Book Library: the only place where its knowledge is |
| [`model/scenarios.ttl`](model/scenarios.ttl) | The scenarios of the Book Library: steps on the test data, without expected results |
| [`data/tutorial-data.ttl`](data/tutorial-data.ttl) | The tutorial's test data, in Turtle |
| [`engine-tests/`](engine-tests/) | The model on the reference engine: the expectations of the tutorial's tests, the checks of the model, the scenarios |
| [`targets/spring-vaadin/`](targets/spring-vaadin/) | The Book Library on the tutorial's stack: the build of a slice on its starter (`build.sh`), the mapping to that starter (`mapping.ttl`, eight statements), our own tests (`tests/`), and a copy of the generated files (`generated/`) |
| [`core/vocabulary/`](../../core/vocabulary/) | The application vocabulary (`app.ttl`) and the scenario vocabulary (`scenario.ttl`). They know no domain |
| [`core/engine/`](../../core/engine/) | Java and Apache Jena: the reference engine, the scenarios, the checks of a model, the review pages |
| [`review.sh`](../../review.sh) | The review, step by step |

## Limits

- **Names from the tutorial's tests.** The Java names, the grid ids and the routes were chosen
  after reading those tests. Two facts came from the tutorial's code, not from its documents: the
  names of the return view, and the date format. The model records the date format as an
  interpretation, with that file as its source.
- **Scope.** UC-001 to UC-003, as the tutorial's release 1.0. The 10 requirements of UC-004 to UC-007 stay
  in the catalog of the model, with their text, marked `app:laterRelease`; no part realizes them.
- **Speed.** Every action runs in a SERIALIZABLE transaction and checks the invariants on all rows.
  It is correct under concurrent actions (our test `ConcurrentActionsTest`), not fast.
- **The oracle is ours.** The scenarios check that a stack does what the model says, not that the
  model is right: steps 1 and 2 check that. They compare the rows of the views and the outcomes of
  the actions through the services of the stack, not its screens: the columns and the texts of an
  empty list are checked by the tutorial's tests only.
- **One stack.** The claim "code is disposable" needs a second stack from the same model. The
  scenarios are ready for it: a generator of its test is the next step. That is not done.

## How we'd know it's wrong

- A layer needs a word of the domain in its generator, not only in the model.
- The vocabulary grows a word for each application.
- The generated stack and the reference engine decide differently on a scenario.
- The model is harder to review than the tutorial's markdown for the same application.
- Writing the generators takes longer than writing the application by hand in the tutorial's way.

## Licence

MIT, as the rest of the repository. The model quotes short parts of the starter project's documents,
with their location.

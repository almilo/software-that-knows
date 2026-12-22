# Book Library: the review

The [Book Library](https://github.com/AI-Unified-Process/book-library) is the example of the
[AI Unified Process](https://unifiedprocess.ai) tutorial. Here, its specification is the source of a knowledge model, which
generates the application on the tutorial's own technology. The question: can a knowledge model be extracted from this
specification, reviewed, and used to generate the application? After the extraction, people work on the knowledge model, not on the
specification ([how](../../README.md)).

**The result** for release 1.0 (search the catalog, borrow a book, return a book): the generated application passes
all 45 tests of the tutorial's finished application, unchanged. What this does not prove is in [Limits](#limits).

## One rule, from its source to the test

No installation is necessary to read this example.

1. **The source**, here a specification (UC-002, BR-003): "A member has at most five active loans at the same time."
2. **The knowledge model** ([`book-library.ttl`](model/book-library.ttl)) says it once, with its message and its sources:

   ```turtle
   lib:MemberShape sh:sparql [
     sh:message "You have five books at home. Return one before you borrow another."@en ;
     sh:select """
       SELECT $this WHERE { ?loan lib:member $this ; app:state lib:Active }
       GROUP BY $this HAVING (COUNT(?loan) > 5)""" ;
     prov:wasDerivedFrom lib:S-UC002-BR003 , lib:S-UC002-A3 ] .
   ```
3. **The generated spec** says it back in words, from the knowledge model only: "There are never more than 5 loans in the state
   «Active» with the same «Member»." A reviewer compares this with step 1 one time, to check the extraction. After a change of the knowledge model, only the items that changed need a new review.
4. **The generated code** has the same rule as SQL ([`Invariants.java`](targets/spring-vaadin/generated/src/main/java/ai/unified/process/demo/book/library/core/model/Invariants.java)):
   `... HAVING (count(*) > 5)`.
5. **The test:** if 5 becomes 6 in the knowledge model, the tutorial's own test of the limit fails (`./review.sh book-library/spring-vaadin mutate`).

## Look first, without an installation

| What | Where |
| --- | --- |
| A video of the workbench, with captions and without sound (5 minutes): from the check of the extraction to the change of a rule | [`workbench-demo.mp4`](workbench-demo.mp4) |
| The workbench: the original spec beside the generated spec, the acceptance and the glossaries | [Spring and Vaadin](targets/spring-vaadin/workbench.html), [React and Bun](targets/react-bun/workbench.html) |
| The generated code | [Spring and Vaadin](targets/spring-vaadin/generated/), [React and Bun](targets/react-bun/generated/src/generated/). For React and Bun it is data, which a [runtime](../../stacks/react-bun/runtime/) shows |
| The knowledge model | [`book-library.ttl`](model/book-library.ttl) |

GitHub shows the source text of an HTML file. To use the workbench, choose "Download raw file" on its page and open the file in a
browser. This copy has only the passages that the knowledge model quotes, with a link to each whole document. Step 1 below shows the
whole documents of the use cases too.

## The review in three steps

Steps 1 and 3 need git, Maven and a JDK 25 (`JAVA_HOME`). Step 2 also needs Docker.

```
git clone --branch claude/inspiring-cerf-0zqm0k-t0sq1c https://github.com/almilo/software-that-knows.git
cd software-that-knows/app-model
```

| Step | Command | What to look for |
| --- | --- | --- |
| **1. Is the knowledge model right?** | `./review.sh book-library/spring-vaadin workbench` | The page opens on the view **Spec**: the original spec beside the generated spec. This checks the extraction. Look for a meaning that differs, is missing or is added |
| **2. Does the application work?** | `./review.sh book-library/spring-vaadin demo` | Open <http://localhost:8080>. Sign in as `dora` (password `dora`), return a book and borrow it again. For `bob`, who has five books, the application refuses a sixth. Ctrl+C stops it |
| **3. Is it the right application?** This is the acceptance | The view **Acceptance** of the same page, with the demo open | 24 items: 7 requirements, 9 assumptions of the specification, 4 decisions of the knowledge model and 4 of the technology. Confirm an item, ask a question or request a change |

One requirement, for example FR-003 Borrow Book, is enough to see how it works. The first time, the
workbench needs about 20 seconds and the demo about 3 minutes (it generates and tests the application first), plus the time to
download the libraries. After that, the demo starts in less than 1 minute.

**To send the results:** "Copy the results" at the end of the page copies them as text. They belong in
[`model/acceptance.ttl`](model/acceptance.ttl), with a pull request or an issue.

### What the steps do on the computer

- They get the tutorial's repository from GitHub, at two fixed commits, and libraries from Maven Central and npm. The demo runs
  the tutorial's starter project with the generated code.
- The command `browser` also downloads the browsers of Playwright (several hundred MB) to its cache. Playwright can then remove
  older versions of its browsers from there.
- They write only to `app-model/.review/` and to the `target/` folders, which Git ignores, and to the caches of
  the tools. To remove everything, delete these folders.
- The demo has test data only. Its database is a Docker container that stops with it, and only this computer can open it.
- The workbench is one file without a connection to a server. The results of a review stay in the browser until somebody
  copies them.

## The same knowledge model on a second technology

`book-library/react-bun` is the same release on React, Bun and PostgreSQL. In every command of this page, it can take the place of
`book-library/spring-vaadin`. It also needs [Bun](https://bun.sh), and Google Chrome for `browser` and `mutate`. Its demo looks different: a button is in each row, and a search starts
while a person types. Such differences are decisions of the technology, and the view **Acceptance** lists them.

| Part | For the second technology |
| --- | --- |
| Knowledge model, scenarios, expected results, test data, vocabulary | No change |
| Results of the acceptance | The 3 confirmed items stay confirmed. Only the 5 decisions of the technology are new |
| Core | The code that reads views, actions and scenarios moved from the first generator into the core. The code generated for the first technology did not change |
| New for every domain | A generator (about 290 lines of Java) and a runtime (about 730 lines of TypeScript and CSS) |
| New for this domain | 3 statements in [`mapping.ttl`](targets/react-bun/mapping.ttl), and the tests |

**How it is tested:** the 23 scenarios with the results of the reference engine, over HTTP and with a sign-in; 4 tests of the access; 2 tests
with actions at the same time; and the tutorial's 14 browser tests. The original browser tests operate the parts of Vaadin, so they
cannot run here: they are written again, step by step, for this user interface.

## More checks

| Command | What it shows | Time |
| --- | --- | --- |
| `./review.sh book-library/spring-vaadin model` | The knowledge model is consistent, and the reference engine gives the results that the tutorial's tests expect (141 tests with those of the core; 116 for `react-bun`) | 10 s |
| `./review.sh book-library/spring-vaadin slice` | The generated application passes the tutorial's 31 tests without a browser, and gives the results of the engine in 23 scenarios (56 tests, with 2 of our own) | 1 min |
| `./review.sh book-library/spring-vaadin browser` | The same, and the tutorial's 14 browser tests | 3 min |
| `./review.sh book-library/spring-vaadin mutate` | The tests pass because of the knowledge model: a changed rule in the knowledge model makes an original test fail | 1 min |
| `./review.sh book-library/spring-vaadin oracle` | The scenarios find code that does not do what the knowledge model says | 1 min |

To change a rule, change the knowledge model: edit [`model/book-library.ttl`](model/book-library.ttl), then run `slice` and `demo`.

## Limits

- **Names.** The names of the Java classes, the routes and the ids of the grids were chosen after reading the tutorial's
  tests. The names of the return view and the format of dates came from its code, not from its documents.
- **Scope.** Only release 1.0. UC-004 to UC-007 are not in the knowledge model yet; some of them need forms, which the generators write only for an application without sign-in.
- **Two technologies, one domain.** The second technology has no forms, so it cannot run the Pet Clinic. Both use PostgreSQL. Its browser
  tests are our own copy of the original ones, not the original ones.
- **Speed.** Every action checks the rules on all rows. It is correct for actions at the same time, not fast.
- **Our own oracle.** The scenarios check that the code does what the knowledge model says. Only the review (steps 1 and 3) checks
  the knowledge model.

The approach does not hold if: a generator needs a term of the domain; the vocabulary needs new terms for each application; the
knowledge model is harder to review than the markdown; a second technology needs a change of the knowledge model; or the generators
take more work than the applications they write.

Two of these count against it so far. For the Pet Clinic, the generator grew by
[more lines than it writes](../pet-clinic/README.md#what-it-cost); the main README says
[why this has less weight now](../../README.md#what-the-knowledge-model-adds). The Pet Clinic also needed 24 new terms in the
vocabulary. The second technology needed none.

## More to read

- [`NOTES.md`](NOTES.md): how the knowledge model replaces each document of the tutorial, how the generators work, and open questions.
- [`model/`](model/): the knowledge model, the scenarios with their results, and the results of the acceptance.
- [`targets/spring-vaadin/generated/`](targets/spring-vaadin/generated/) and [`targets/react-bun/generated/`](targets/react-bun/generated/): the
  generated code, to read without a build.

The licence of this work is MIT. The quotes from the tutorial belong to its authors.

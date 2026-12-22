# Pet Clinic: the review

The [Pet Clinic](https://github.com/AI-Unified-Process/petclinic) of the [AI Unified Process](https://unifiedprocess.ai)
is the Spring PetClinic sample with a specification, which is the source of the knowledge model. It is the second domain here. The question: do the same core and
the same technology as for the [Book Library](../book-library/README.md) work for another application?

**The result** for five use cases (find an owner, see an owner, register an owner, add a pet, book a visit): the
generated application passes the 72 use case tests and 5 browser test cases of the finished application, unchanged. No
term of the domain is in the core or in the generator. But both had to grow: see [What it cost](#what-it-cost).

## Look first, without an installation

| What | Where |
| --- | --- |
| The workbench: the original spec beside the generated spec, the acceptance and the glossaries | [Spring and Vaadin](targets/spring-vaadin/workbench.html) |
| The generated code | [Spring and Vaadin](targets/spring-vaadin/generated/) |
| The knowledge model | [`pet-clinic.ttl`](model/pet-clinic.ttl) |

GitHub shows the source text of an HTML file. To use the workbench, choose "Download raw file" on its page and open the file in a
browser. This copy has only the passages that the knowledge model quotes, with a link to each whole document. Step 1 below shows the
whole documents of the use cases too.

## The review in three steps

Steps 1 and 3 need git, Maven and a JDK 25 (`JAVA_HOME`). Step 2 also needs Docker. Run the commands in `app-model/`.

| Step | Command | What to look for |
| --- | --- | --- |
| **1. Is the knowledge model right?** | `./review.sh pet-clinic/spring-vaadin workbench` | The page opens on the view **Spec**: the original spec beside the generated spec. This checks the extraction. Look for a meaning that differs, is missing or is added |
| **2. Does the application work?** | `./review.sh pet-clinic/spring-vaadin demo` | Open <http://localhost:8080> and "Find Owners". `Davis` gives a list; `Coleman` opens the page of the only owner. Add a pet, then a visit. Ctrl+C stops it |
| **3. Is it the right application?** This is the acceptance | The view **Acceptance** of the same page, with the demo open | 31 items: 20 requirements, 5 decisions of the knowledge model and 6 of the technology. Nobody has confirmed one yet |

The other checks are those of the Book Library, with this target:

| Command | What it shows |
| --- | --- |
| `./review.sh pet-clinic/spring-vaadin model` | The knowledge model is consistent, and the reference engine gives the expected results |
| `./review.sh pet-clinic/spring-vaadin slice` | 132 tests: 72 original use case tests, 28 tests of the starter for its architecture and conventions, 32 scenarios |
| `./review.sh pet-clinic/spring-vaadin browser` | The same, and the original browser tests that go through these use cases only: TC-001, TC-002, TC-003, TC-007, TC-009 |
| `./review.sh pet-clinic/spring-vaadin mutate` | Without the rule for the birth date in the knowledge model, an original test fails |
| `./review.sh pet-clinic/spring-vaadin oracle` | With another order of the visits in the generated code only, six scenarios fail |

## What is different from the Book Library

- There is no sign-in. The role says whom a part is for, and the application does not check it.
- Most use cases are forms: values to enter, a message at each field, a page that opens after the action.
- One page shows an owner, the pets of the owner and the visits of each pet.
- The project has its tables already. The generator uses them and writes no migration.

## What it cost

| Part | Change for this domain |
| --- | --- |
| Vocabulary | 24 new terms in `app.ttl` (71 before) and 2 in `scenario.ttl`. The knowledge model of the Book Library uses none of them |
| Core, Java | 889 lines added, 180 removed |
| Generator of the stack | 1,087 lines of Java and 717 lines of templates added, 17 lines removed |
| Terms of the domain in the core or the stack | None (`NoDomainTest`) |
| Generated code of the Book Library | No change |
| Generated for this domain | 847 lines of Java, and the test of the scenarios |
| Knowledge model | 746 lines, of which 383 are the quoted sources and the decisions |

**What this says.** The separation holds: the new parts have no term of the domain, and a small knowledge model with neutral names
tests them ([`fixture-forms`](../../core/fixture-forms/README.md)). For this domain, the generator grew by
more lines than it writes ([why this is not the measure](../../README.md#what-the-knowledge-model-adds)). The new terms are general (a form, a page of one row, a unique value), but
only a third domain can show if they are enough.

## Limits

- **Names and texts.** The names of the Java classes and the addresses follow the original tests and documents. Some texts
  are only in the finished code, not in its documents; the knowledge model marks them as decisions.
- **Written by hand.** Two small files are in [`additions/`](targets/spring-vaadin/additions/): the page for an address without a row (UC-010, a
  later release), and a class that the original tests use.
- **Scope.** UC-001, UC-002, UC-006, UC-008 and UC-010 are not in the knowledge model. "Edit Owner" and "Edit Pet" are there as buttons
  without a page. The menu is from the original starter project, so it also has "Veterinarians" (UC-002) and "Error" (UC-010, a
  demonstration of a failure). For all of these, the application says "This page does not exist in this release."
- **Not in the knowledge model.** That the list loads more rows while a person scrolls (UC-004, A4 and BR-002). The generated list does it.
- **Two ways in one generator.** An application with sign-in and one without use different templates. A knowledge model that needs both
  forms and sign-in stops the generator with a message.

## More to read

- [`model/`](model/): the knowledge model, the scenarios and their results.
- [`targets/spring-vaadin/generated/`](targets/spring-vaadin/generated/): the generated code, to read without a build.

## Licence

This folder has the [Apache License 2.0](../../../LICENSES/Apache-2.0.txt), as the
[Pet Clinic of the AI Unified Process](https://github.com/AI-Unified-Process/petclinic/tree/5ecf1c9e00fe3f1ee6a8721626e6bed122781794)
that it comes from. What was taken and changed: the knowledge model quotes its documents and code and says formally what they
say, the test data comes from it, the generated code follows its names and texts, and `OwnerRouteParameters` follows a class of it.

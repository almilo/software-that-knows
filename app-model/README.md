# app-model

Applications from a knowledge model: one ontology per domain, a reference engine that runs it, and
generators that write the code of each stack from it.

The folders follow three rules, which the build and a test enforce:

- **The core knows no domain and no stack.**
- **A stack knows no domain.**
- **A domain knows no stack.** A *target* is one domain on one stack: the only place where both
  meet.

```
app-model/
├── core/
│   ├── vocabulary/        app.ttl (the application vocabulary), scenario.ttl (the scenario vocabulary)
│   ├── fixture/           a small model with neutral names, its data and scenarios: the core and the stacks test on it
│   ├── engine/            the reference engine, the scenarios, the checks of a model, the review pages
│   └── relational/        the model as tables, its SPARQL as PostgreSQL, the migration
├── stacks/
│   └── spring-vaadin/     the generator for Spring Boot, Vaadin, jOOQ and PostgreSQL
├── domains/
│   └── book-library/      the model, its scenarios, its test data, its tests on the engine
│       └── targets/
│           └── spring-vaadin/   the mapping to the starter, the build, our own tests, the generated files
└── review.sh              ./review.sh help: the steps of a review, demo first
```

| Domain | Targets | Start with |
| --- | --- | --- |
| Book Library: the example application of the AI Unified Process tutorial, release 1.0 (UC-001 to UC-003) | `spring-vaadin` | [`domains/book-library/README.md`](domains/book-library/README.md) |

How the rules are checked:

- **Maven modules:** `core/engine` ← `core/relational` ← `stacks/*/generator`. A domain has no code
  that a stack or the core uses.
- **`NoDomainTest`:** each domain lists its words in `model/domain-words.txt`. No code of the core
  or of a stack may contain the words of any domain.
- **`ModelChecks`:** the checks of a model (sources, requirements, interpretations, reachable
  actions) belong to the core and run on every domain.
- **The fixture:** [`core/fixture/`](core/fixture/) is a small model with neutral names (an item, a
  holder, a hold). The engine gives the results that its scenarios expect (`FixtureTest`), and each
  stack generator writes its code from it (`FixtureGenerateTest`). So the core and the stacks are
  tested without a domain.

Build and test everything: `mvn test` in this folder, with a JDK 25.

# From spec to application in four steps

**Draft 3, 2026-12-23, after two tests.** The model did not find clearly more errors in a spec ([test 1](../spec-review-test/README.md)), and it did not give a more correct application ([test 2](../code-or-model-test/README.md)).

**So this process is not a general way to build applications.** For one application of a normal size, use the [AI Unified Process](https://unifiedprocess.ai/methodology.html) as it is. Use this process only if you need one of these:

- **The same rules in more than one application or technology.**
- **Proof:** each result must name the rule and the source behind it, for example in health or public benefits.

Both reasons are expected from earlier work and are not measured against code from the text.

## The idea in one sentence

**Agents propose, programs decide, people answer.**

An agent is good at reading text, but it can give a different answer each time. A program gives the same answer each time, but it cannot read text. A person knows what the library wants, but has little time. Each step uses the one that fits.

## The four steps

```mermaid
flowchart LR
  A["1 Describe<br>person + agent"] --> B["2 Formalize and ask<br>agent asks, person answers"]
  B -- "answer goes into the text" --> A
  B -- "no open question" --> C["3 Generate<br>program"]
  C --> D["4 Compare<br>program + person"]
  D -- "change" --> A
```

| Step | What happens | Who | Same result each time? | What it leaves |
|---|---|---|---|---|
| **1 Describe** | Write use cases, rules and data in plain text | Person, with an agent | No | The spec (Markdown) |
| **2 Formalize and ask** | Write the same meaning as a model. Each part names its sentence in the spec. **Each guess becomes a question** | Agent writes, **person answers** | **No** | The model, the questions, the answers |
| **3 Generate** | Write the database, the server and the pages from the model | Program | **Yes** | The application |
| **4 Compare** | Run the same examples on the model and on the application. A person tries the use case | Program, then person | Program: yes | Test results, acceptance |

## An example, from start to end

1. **Describe:** one place says "at most three active loans", another says "fewer than five".
2. **Formalize and ask:** the agent must write one number, so it cannot pass over the problem. It asks: *"Ana has three books at home. Can she borrow one more?"* The answer goes into the spec. Then the agent writes the rule and links it to UC-002 BR-003.
3. **Generate:** the generator writes the check in SQL and the message on the page.
4. **Compare:** the model says that the sixth loan is refused. The application must say the same.

## Where it is deterministic, and why not everywhere

There is **one border**: step 2. Text can have more than one meaning, so no program can translate it safely. After step 2, everything has one meaning, and programs do the work.

So the risk is in one place, and three things control it:

- **Links:** each part of the model names its sentence. A part without a source is refused.
- **Questions:** the agent writes down each guess. A guess that nobody sees is the largest risk.
- **Read back:** a program writes the model as plain sentences. An agent compares them with the spec in both directions, and a person reads only the differences. In [test 3](../jev-comparison-test/README.md) this left 38 of 263 items to read, with all 12 known errors.

**More agents are not a control.** In the test, three agents made the same guess for each of the 12 errors. Agreement between agents does not show that they are right.

A generator is also written by an agent, but only once for each technology. After that it is a normal program with tests.

## What each part gives

| Part | Value | State |
|---|---|---|
| Model with links | You see which sentence is behind each rule | Shown, 2 domains |
| Questions from step 2 | Problems of the spec are visible before there is code | Shown in one small test: 12 of 12 errors, and 10 of 12 with a Markdown review. The difference is too small to be sure |
| Generator | The same model gives the same code | Shown, 2 technologies |
| Expected results from the model | One set of examples checks each technology | Shown, 2 technologies |
| More correct than code that an agent writes from the text | None in one test: 0 wrong calls on both sides, and after a change only the models had errors | **Not confirmed** |
| Less time for review | A person answers questions, and does not read code | Not measured |

## What it costs

- An engineer must be able to read the model. The person who knows the domain does not.
- Each technology needs a generator. It can write only what the model can say.
- What does not fit is written by hand, outside the generated code. In test 2, one of four changes did not fit.

## Together with the AI Unified Process

This is not a second process. It fits between the commands of [AI UP](https://unifiedprocess.ai/methodology.html):

| AI UP today | With the model |
|---|---|
| `/requirements`, `/entity-model`, `/use-case-spec` | The same: step 1 |
| `/spec-review`: a fixed lint and advice from an agent | Stays, and comes first: it is cheaper than step 2 and found 10 of 12 errors |
| `/use-case-implement`: an agent writes the code | Step 3: a program writes the parts that the model can say. An agent writes the rest |
| `/use-case-test`: an agent writes the tests | Step 4: the expected results come from the model |

**Do not start with the model only to find errors or to get more correct code.** AI UP does both as well, with less work.

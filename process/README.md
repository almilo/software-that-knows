# From spec to application in four steps

**Draft 2, 2026-12-23, after the [test](../spec-review-test/README.md).** Draft 1 had a step in which a program compared several models to find errors in the spec. The test showed no gain, so the step is gone. The table "What each part gives" says what is shown and what is only expected.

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
- **Read back:** a program writes the model as plain sentences. A person compares them with the spec.

**More agents are not a control.** In the test, three agents made the same guess for each of the 12 errors. Agreement between agents does not show that they are right.

A generator is also written by an agent, but only once for each technology. After that it is a normal program with tests.

## What each part gives

| Part | Value | State |
|---|---|---|
| Model with links | You see which sentence is behind each rule | Shown, 2 domains |
| Questions from step 2 | Problems of the spec are visible before there is code | Shown in one small test: 12 of 12 errors, and 10 of 12 with a Markdown review. The difference is too small to be sure |
| Generator | The same model gives the same code | Shown, 2 technologies |
| Expected results from the model | One set of examples checks each technology | Shown, 2 technologies |
| Better than code that an agent writes from the text | Fewer differences between spec and application | **Not tested** |
| Less time for review | A person answers questions, and does not read code | Not measured |

## What it costs

- An engineer must be able to read the model. The person who knows the domain does not.
- Each technology needs a generator. It can write only what the model can say.
- What does not fit is written by hand, outside the generated code.

## Together with the AI Unified Process

This is not a second process. It fits between the commands of [AI UP](https://unifiedprocess.ai/methodology.html):

| AI UP today | With the model |
|---|---|
| `/requirements`, `/entity-model`, `/use-case-spec` | The same: step 1 |
| `/spec-review`: a fixed lint and advice from an agent | Stays, and comes first: it is cheaper than step 2 and found 10 of 12 errors |
| `/use-case-implement`: an agent writes the code | Step 3: a program writes the parts that the model can say. An agent writes the rest |
| `/use-case-test`: an agent writes the tests | Step 4: the expected results come from the model |

**Do not start with the model only to find errors in a spec.** For that, `/spec-review` is almost as good and needs nothing new. The model is worth its cost only if you also use step 3 or 4.

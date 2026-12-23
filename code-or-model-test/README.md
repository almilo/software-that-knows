# Test: is an application from a model closer to the spec than code from the text?

2026-12-23. **Result: no. Both were correct on the first spec. After a change of the spec, the code was still correct and the models were not.** The rules were fixed before the start ([PLAN.md](PLAN.md)).

Three agents wrote the server logic of Search, Borrow and Return directly from the Markdown, with their own tests. Three other agents wrote a model from the same Markdown. Then each agent got a changed spec. A reference, written only from the text, checked 3,855 calls on 480 random libraries each time.

| | Code from the text (3) | Model from the text (3) |
|---|---|---|
| Wrong calls, first spec | 0, 0, 0 | 0, 0, 0 |
| Wrong calls, changed spec | **0, 0, 0** | **19, 19, 19** |
| Causes | none | one: a search with more than one word |
| Lines, first spec | 153 to 155 | 586 to 750 |
| Lines changed (old and new) | 36 to 39 | 78 to 146 |
| Tokens of one agent, both rounds | 96,000 to 98,000 | 157,000 to 167,000 |

## The changes
Loan limit from five to three, and old loans stay; no borrowing with an overdue loan; an order for the loans; a search in which each word can be in a different field ([spec-changes.diff](spec-changes.diff)). Both sides made the first three correctly.

## What we learned
- **The language is a limit.** It cannot say the new search. All three agents reported this. Somebody must first extend the language, the engine and each generator.
- **The engine checks all stored data after each action.** One old row that breaks a rule stops everyone. All three agents found this and wrote a workaround: an extra property on the new loan. That is programming, not knowledge.
- **The published model does not follow the spec** in 176 of the 3,855 calls: when more than one check fails, it shows all messages, and the use case stops at the first. A generator copies such an error exactly.

## Limits
- A small application, and a very good spec. Only server logic: no pages, no database of a real product, no large code base.
- The models ran in the reference engine and not as generated code. The generators are tested against this engine.
- One kind of agent wrote everything, the reference too. An equal misreading by all would not show.
- I chose the four changes and knew that the search could be difficult for the language. Without it, both sides are equal: 0 wrong calls. That is still no advantage for the model.
- After the start I corrected one line of `run-code.ts` (an empty text in place of `null`); the agents did not see it.

## Run it
`python3 cases.py`, `python3 oracle.py 1`, `bun run-code.ts $PWD/round1/code1 out.json`, `python3 compare.py 1 out.json`. Use 2 for the changed spec. `cases.py` and `oracle.py` need no other files. `RunModel.java` needs the engine of `app-model`.

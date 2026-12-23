# Test: can JEV compare the spec with the text from the model, in place of a person?

2026-12-23. **Result: JEV finds the errors, but an ordinary agent does the job better.** Both found the 12 known errors. After the agent, a person must read about a third as many items.

A program makes plain sentences from a model. 12 known errors were put into two copies of the library model ([errors.json](errors.json)). The questions, the limit and the rule were fixed before ([PLAN.md](PLAN.md)); a practice copy with other errors was used to write the questions.

| | JEV (3 runs) | Ordinary agent (1 for each copy) | Person alone |
|---|---|---|---|
| Errors found, of 12 | 12, 11, 12 | 12 | not tested |
| Items that a person must read, of 263 | 106, 104, 105 | **38** | 263 |
| Time for one copy | **less than 1 second** | 20 to 32 seconds | |
| Tokens for one copy | about 85,000 | about 86,000 | |
| Gives a reason | no, only a probability | **yes** | |

JEV passes the rule of the plan (at least 10 errors, at most half of the items). It is not better than the agent.

## Details
- For the model without added errors, JEV still asks a person to read 35 to 40 of 132 items. Many are correct sentences.
- Both directions are necessary. A missing rule shows only when each statement of the spec is checked against the generated text.
- The agents named real gaps of the generated text: the check digit of the ISBN, the 1 to 999 copies, the values of a member, and the order of the checks for Borrow. The last one is an error of the published model.
- One JEV run missed "the return page shows returned loans too": the probabilities were close to the limit.

## Limits
- One small domain, 12 errors that I made, one agent for each copy, one set of questions. Better questions can reduce the false alarms of JEV.
- The agent is the same kind that wrote the models and this test. JEV is independent of it, and this test does not measure the value of that.
- The price was not compared.
- The JEV library for JavaScript (0.7.0) failed with Bun 1.4.5 ("Body already used"), so `jev.ts` calls the API directly.

The scripts hold the paths of the test machine. The spec is from [AI UP](https://github.com/AI-Unified-Process/book-library); its texts belong to its authors.

# Test: does a formal model find more errors in a spec?

2026-12-23. **Result: no clear advantage.** The rule was fixed before the errors were known ([PLAN.md](PLAN.md)): the machine method must find at least 3 errors more than a review of the Markdown. It found 2 more, and none of them came from the machine.

An agent that did not know the methods put 6 errors into each of two copies of the Book Library spec: contradictions, missing rules, unclear sentences.

| Method | Errors found, of 12 | One agent, of 6 | False alarms |
|---|---|---|---|
| **A** Review of the Markdown with the checklist of AI UP (`/spec-review`), 3 agents for each copy | 10 | 5.0 | 2 |
| **B** An agent writes the published kind of model and notes each problem, 3 agents for each copy | 12 | 5.7 | 2 |
| **The machine alone**: a program compares the 3 models on small situations, an agent explains the output | 4 | | 0 |
| **C** B and the machine | 12 | | 2 |

## Why the machine gave nothing new

**For every error, the three agents made the same guess.** The spec said "three" in one place and "five" in others: all three wrote 5. So the programs had nothing to compare. The four errors in the list of the machine were not found through a difference between the models: the agent saw them when it read the output beside the spec.

The machine did show differences where the original spec is silent: is an empty title allowed, and in which order do loans of the same moment stand.

## Why the notes of the model writers were good

A model needs one value where a text can stay vague. Both errors that only B found are of this type: must the check digit of the ISBN be valid (2 of 3 agents), and does the order by author ignore upper and lower case (3 of 3).

But the difference is only 2 errors, on one small and very good spec. The instructions were also different: only the model writers were told to note each guess. A better Markdown checklist could perhaps find the same. A model writer also used about a third more tokens.

## Limits

One domain, 12 errors, one kind of agent for all roles. One agent judged all findings; I checked the decisions for the errors that A missed, for all "partial" and "false" and for the machine. The program is a search on random situations, not a proof.

## Files

`PLAN.md`, `FROZEN.txt` (checksums and time), `Search.java` (the program), `errors.json` (the answer key), `names.json` (which list is from whom), `lists-*.json`, `verdicts.json`, `score.py`, `machine-*.txt`, `models/`. The spec is from [AI UP](https://github.com/AI-Unified-Process/book-library), commit 007e256; its texts belong to its authors.

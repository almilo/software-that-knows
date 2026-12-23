# Plan, fixed before the errors were known (2026-12-23)
Two copies of the Book Library spec, 6 errors in each (2 contradictions, 2 missing rules, 2 unclear sentences), put in by an agent that does not know the methods.

- **A, Markdown only:** 3 separate agents for each copy, with the reviewer and the checklist of AI UP (`/spec-review`) and the output of its lint.
- **B, published model:** 3 separate agents for each copy write a knowledge model from the spec, with the current checks, and note each problem of the spec that they meet.
- **C, B plus the machine:** the 3 models run on the same small situations (`Search.java`, frozen: FROZEN.txt). One agent turns each difference and problem into a finding. It sees the output, the models and the spec, and each finding must name a line of the output.

Score: an agent that does not know which method a list comes from compares each finding with the answer key. An error is found if a finding names the same problem, so that a person would correct it. I check each decision.
Counts for each method: errors found by all agents together (of 12), the mean for one agent, findings that are no problem of the spec (false alarms), and other real problems.

**C is better than A only if** C finds at least 3 errors more than A (all agents together), and not more than twice as many false alarms.

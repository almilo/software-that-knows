# Test 2: is an application from a model closer to the spec than code that an agent writes from the text?
Fixed before any agent started.
- **Code:** 3 agents each write the server logic of UC-001 to UC-003 from the Markdown, with their own tests, for the interface in INTERFACE.md.
- **Model:** 3 agents each write a knowledge model from the same Markdown, with the checks of the kit. The reference engine runs it. (The generators are tested against this engine, so the model is the only part that an agent writes.)
- **Round 2:** each agent gets the changed spec (spec2) and changes its own work: loan limit 5 to 3 with old loans that stay, a new rule for overdue loans, a search with more than one word, an order for the loans.
- **Check:** 480 random libraries, 3,855 calls, in both rounds. The reference (oracle.py) is written from the text only. If the reference and an application differ, the text decides; if the text is open, the difference does not count.
- **Count:** wrong calls, and kinds of wrong behaviour (causes), for each application and round. Also: does a change break something that was right before? Tokens and time.
- **Rule:** the model has a clear advantage only if the three model applications have together fewer causes of wrong behaviour than the three code applications, in both rounds together, and at least 3 fewer. If the code applications have 0 to 2 causes in total, the model has no clear advantage for correctness in an application of this size.
- Limits known now: small application; the published model exists already and is reported only as information; same kind of agent everywhere; no web pages.

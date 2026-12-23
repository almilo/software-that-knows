# Test 3: can JEV compare the spec with the text from the model, in place of a person?
Fixed before JEV or an agent saw copy X or Y. Practice copy Z (4 other errors) was used to write the questions.
- 12 known errors in two copies of the library model (errors.json). A program makes the sentences from each copy.
- JEV gets one question for each generated sentence (does the spec agree?) and one for each statement of the spec (does the generated text contain it?).
- A person must read an item if the probability of "agrees" (with "technical") is below 0.5. Each version runs 3 times.
- One ordinary agent for each copy does the same job and gives the items that a person must read.
- An error is found if one of its items (KEY.py) is in the list to read.
- **JEV is useful if it finds at least 10 of 12 errors, not more than one fewer than the agents, and a person must read at most half of the items.**

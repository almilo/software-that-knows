# Format of the findings
A JSON array. One object for each separate problem: {"id":"1", "where":"file and element, such as UC-002 step 4", "problem":"what is wrong, missing or unclear, in one or two sentences, with the words of the spec that matter", "effect":"what an application would do differently", "question":"the question for the person who knows the library"}
Only problems that can change what the application does, or which data it accepts, in UC-001, UC-002 or UC-003. No findings about wording, format, status, links or process.

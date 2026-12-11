# Lab 2: Required answers, limits and help

A type is not all that an ordinance says about an answer. It says whether the person must give it, which values it can take, and what the person needs to know to give it. SHACL says the same with a few more properties of the field:

- `sh:minCount 1`: the answer is required. Without it, the answer is optional.
- `sh:minInclusive` and `sh:maxInclusive`: the smallest and the largest number.
- `sh:minLength` and `sh:maxLength`: the shortest and the longest text.
- `sh:pattern`: a regular expression that the text must match.
- `sh:description`: a help text, shown under the field.

The form checks the answers against them as you type, and the required fields get a star.

## Your task

The model has most of these, but not all. "Must" in the ordinance means required, "may" means optional.

1. Read the Spec article by article. Note every "must", every limit and every explanation.
2. Check each field in Fields, or read To spec next to the Spec: what is missing?
3. Add what is missing: one required answer, one limit of a number, two limits of a text and a help text.

Try the form as you go: leave a required field empty, type a negative amount, or an IBAN that does not begin with two letters.

## Do and don't

- Do write regular expressions in a string: `sh:pattern "^[A-Z]{2}[0-9]{2}"`.
- Don't put a limit of numbers on a text, or a limit of texts on a number: the form ignores it.

# Lab 2: Required answers, limits and help

A type is not all that an ordinance says about an answer. It says whether the person must give it, which values it can take, and what the person needs to know to give it. Claude wrote each of these as one more property of the field:

- `sh:minCount 1`: the answer is required ("must"). Without it, the answer is optional ("may").
- `sh:minInclusive` and `sh:maxInclusive`: the smallest and the largest number.
- `sh:minLength` and `sh:maxLength`: the shortest and the longest text.
- `sh:pattern`: a regular expression that the text must match.
- `sh:description`: a help text, shown under the field.

## Explore

1. In Spec, click [the account for the payment](field:iban). Art. 5 para. 1 says four things about it: it must be given, it has 15 to 34 characters, and it begins with two capital letters and two digits. Find the four in its property shape.
2. Try them in the form: type an account that begins with digits, or a negative vested benefit. Turn on Show the missing answers to see the required fields.
3. Open To spec, and read Art. 3 next to the Spec: the help text of Art. 3 para. 2 is the "(3) The form explains" of the contributions.

## The amendment

The amendment of 1 March 2027 changes what the answers must be. Carry it into the model:

1. Art. 3 para. 1: [the contributions](field:annualContribution) are now required.
2. Art. 4 para. 2 is new: give [the months](field:insuredMonths) a help text.
3. Art. 5 para. 1: [the account](field:iban) is now Swiss: change its lengths and its pattern.
4. Art. 5 para. 2: [the remark](field:remark) can be longer.

You are done when To spec says what the amended Spec says. Then compare your fields with Claude's, below.

## Try

- Write the pattern without `^`: an account with CH anywhere in it now passes. A pattern matches anywhere unless you anchor it.
- Put `sh:maxLength` on the vested benefit: the form ignores it, because a limit of texts does not apply to a number.

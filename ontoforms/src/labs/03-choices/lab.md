# Lab 3: Choices

Some answers come from a list. In SHACL, `sh:in` gives the list: `sh:in ( eo:employed eo:selfEmployed )`. Each choice is a resource of the model, not a text, so the rules of a model can talk about it, and its label can change, or exist in another language, without changing the answers. The form shows a choice by its `rdfs:label`, and a list of choices as a select.

## Your task

1. A situation of Art. 4 is missing from the list of [the situation](field:status). Add it to `sh:in`, and give it a label.
2. One choice has no label: the form shows its name instead. Give it one, as the ordinance writes it.
3. Read Art. 3 para. 1 again. [The insurance](field:insured) is a checkbox, and a checkbox that the applicant has not ticked reads as a no. Make it a choice of yes or no, like [the work](field:worked).

## Do and don't

- Do reuse `eo:yes` and `eo:no`: the same answer should be the same resource everywhere in the model.
- Don't write a choice as a string, for example `sh:in ( "Employed" )`. It works in the form, but the label is then the answer, and a rule cannot tell the choice from its label.
- A field has either `sh:in` or `sh:datatype`. When you add `sh:in`, remove `sh:datatype`.

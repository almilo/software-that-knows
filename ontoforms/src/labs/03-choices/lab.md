# Lab 3: Choices

Some answers come from a list. In SHACL, `sh:in` gives the list: `sh:in ( eo:employed eo:selfEmployed )`. Claude wrote each choice as a resource of the model, not as a text: the rules of a model can then talk about it, and its label can change, or exist in another language, without changing the answers. The form shows a choice by its `rdfs:label`, and a list of choices as a select.

## Explore

1. In Spec, click [their situation on the day of the birth](field:status). Fields shows its `sh:in`, and below the shapes, the label of each choice.
2. Compare [the insurance](field:insured) and [the work](field:worked). Both are yes or no, but Art. 3 para. 2 adds that the form does not assume an answer. An unticked checkbox reads as a no, so Claude wrote the work as a choice of `eo:yes` and `eo:no`, and the insurance as a checkbox.
3. Open To spec: each choice is an item of the list of its article.

## The amendment

The amendment of 1 March 2027 changes the lists. Carry it into the model:

1. Art. 2 para. 1: "the other parent" becomes "the other legal parent". Change the label of the choice, and the question. The answers do not change: the choice is the same resource.
2. Art. 3 para. 1: the form must not assume an answer to [the insurance](field:insured) either. Make it a choice of yes or no, like the work.
3. Art. 4: a new situation comes before the last one, and the last one changes its wording. Add the choice to `sh:in`, with a label.

You are done when To spec says what the amended Spec says. Then compare your fields with Claude's, below.

## Try

- Write a choice as a string: `sh:in ( "Employed" )`. It works in the form, but the label is then the answer, and a rule cannot tell the choice from its label.
- Leave `sh:datatype` next to `sh:in`: the form takes `sh:in`. A field has one or the other.
- Remove the label of a choice: the form shows its name instead.

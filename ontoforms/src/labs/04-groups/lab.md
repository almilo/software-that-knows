# Lab 4: Groups and order

A long form reads better in parts. In SHACL, a part is a `sh:PropertyGroup` with a label and a `sh:order`, and a field joins it with `sh:group`. Within a group, the fields follow their `sh:order`. The form shows the fields without a group first, then each group in its order. RDF itself has no order: the order of the lines in the Turtle file does not count.

## Your task

The ordinance has three chapters, and the model only two groups.

1. Add the group for Chapter 3, The money, after the other two.
2. Put [the amount](field:amount) and [the earlier withdrawal](field:earlierWithdrawal) in it: they are the two fields that the form shows first, without a group.
3. In The home, the fields are not in the order of Art. 3. Change their `sh:order` so that [the purpose](field:purpose) comes first and [the address](field:address) last.

You are done when the form reads like the ordinance: You, The home, The money, each with its fields in the order of the articles.

## Do and don't

- Do number the fields of each group from 1: `sh:order` counts within a group.
- Don't move the lines around to change the order: try it, and see that the form does not change.

# Lab 4: Groups and order

A long form reads better in parts. Claude wrote each chapter of the ordinance as a `sh:PropertyGroup`, with a label and a `sh:order`, and put each field in its chapter with `sh:group`. Within a group, the fields follow their `sh:order`, as the paragraphs of the articles. RDF itself has no order: the order of the lines in the Turtle file does not count.

## Explore

1. Read the chapters of the Spec, then the groups of the form: You, The home, The money.
2. In Spec, click [what they use the money for](field:purpose). Its property shape has `sh:group wef:home` and `sh:order 1`: the first paragraph of Art. 3.
3. Open To spec: a chapter for each group, the articles numbered across them.

## The amendment

The amendment of 1 March 2027 changes the layout. Carry it into the model:

1. Chapter 1a is new: add a group for it, between You and The home. Its `sh:order` must put it there.
2. Art. 2 para. 2 moves into the new chapter: put [the marriage](field:married) in the new group.
3. Art. 2a para. 2 is new: add a field for [the children](field:children), with the `sh:path wef:children`, in the new group.
4. Art. 3 changes the order of its paragraphs: change the `sh:order` of the fields of The home.

Give the moved and the new fields the new articles as sources: `ord:Art2a-1` and `ord:Art2a-2`, each with a label, as in Model.

You are done when the form reads like the amended Spec, and so does To spec. Then compare your fields with Claude's, below.

## Try

- Move the lines of a field to another place in Fields: the form does not change.
- Give two groups the same `sh:order`: the form puts them in the order of their names.
- Remove `sh:group` from a field: it moves to the top of the form, outside every group.

# Lab 1: Fields and their types

Claude read the ordinance (Spec) and wrote the model (Model). The form on the right runs from the model: nothing in the app knows this ordinance. In this lab you see how a sentence of the ordinance becomes a field, and you carry a change of the ordinance into the form.

## Explore

A field of the form is a property shape of SHACL. Its `sh:path` names the answer, its `sh:name` is the label that the person reads, and its `sh:datatype` says what kind of answer it takes. The datatype chooses the widget:

- `xsd:string`: a text box
- `xsd:date`: a date picker
- `xsd:integer`: a whole number
- `xsd:decimal`: a number, with decimals
- `xsd:boolean`: a checkbox

1. In Spec, click [the first day of their leave](field:leaveStart). Fields shows the property shape that Claude wrote for it: "the first day" became `xsd:date`, and the form shows a date picker.
2. Open To spec. A program wrote the model back as an ordinance. Read it next to the Spec: each article asks for the same answer, of the same kind. This is how you check a model without reading its Turtle.
3. Turn on Find in model above the form, and click a field: you land on its property shape.

You can ignore `sh:order` and `prov:wasDerivedFrom` for now: the first puts the fields in order, the second names the article that a field comes from.

## The amendment

The Spec ends with an amendment of 1 March 2027. The model was written before it. Carry it into the model, as Claude would:

1. Art. 3 para. 2 now counts half days. Which datatype takes them? Change it in Fields.
2. Art. 4 para. 3 is new: add a field for it. Copy a property shape, and give it the `sh:path eo:partTime` (the Spec links to the field by this name), a `sh:name`, the datatype of a yes or no, and the next `sh:order`. Its source is `ord:Art4-3`: add `ord:Art4-3 a prov:Entity ; rdfs:label "Art. 4 para. 3"@en .` below the shapes.

You are done when the link of the new paragraph in the Spec works, and To spec says what the amended Spec says. Then compare your fields with Claude's, below.

## Try

- Change a datatype to `xsd:gYear`: the form does not know it, says so, and shows a text box.
- Change a `sh:path`: the links of the Spec to that field stop working. The path is the name of the answer, not a label.

Reset lab restores the model as it was.

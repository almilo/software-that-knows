# Lab 1: Fields and their types

A field of the form is a property shape of SHACL. Its `sh:path` names the answer, its `sh:name` is the label that the person reads, and its `sh:datatype` says what kind of answer it takes. The datatype chooses the widget:

- `xsd:string`: a text box
- `xsd:date`: a date picker
- `xsd:integer`: a whole number
- `xsd:decimal`: a number, with decimals
- `xsd:boolean`: a checkbox

## Your task

Whoever wrote this model typed three answers as text, but the ordinance says otherwise.

1. Read the Spec: what kind of answer does each article ask for?
2. Compare it with the form on the right, or with To spec, which the model writes back as an ordinance.
3. In Fields, change the `sh:datatype` of the three fields. The form changes as you type.

You are done when every widget fits its article: [the first day of the leave](field:leaveStart) is a date, [the income](field:monthlyIncome) a number and [the insurance](field:insured) a checkbox.

## Do and don't

- Do change `sh:datatype` only.
- Don't change `sh:path`: it is the name of the answer, and the Spec links to the fields by it.

## How to move around

- Click an underlined part of Spec, To spec or this text to jump to its field in Fields.
- Turn on Find in model above the form, then click a field of the form.
- Reset lab restores the model as it was.

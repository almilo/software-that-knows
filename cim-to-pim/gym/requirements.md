# A gym: classes and bookings

Written before the model, the profile and the first run. The generators and the vocabularies were frozen (commit 6bb65ea).

A gym has classes. A trainer gives each class. Members book places. A receptionist plans the classes and registers the members.

The prediction: **terms** = the domain model says it with the terms that exist. **query** = a person writes a query in the
domain model, the programs do not change. **no** = not possible without a change of a program or a vocabulary.

| Id | Requirement | Prediction |
|---|---|---|
| G1 | Everyone sees the classes that have not started, the soonest first, with name, trainer, start, minutes and free places. | no: a state that depends on the time now, and the order |
| G2 | A member books a place in a class. | terms |
| G3 | A class never has more bookings than places. | terms |
| G4 | A member has at most one booking of a class that is not cancelled. | terms |
| G5 | A member has at most 3 bookings of classes that have not started. | query |
| G6 | Nobody books a class that has started. | query |
| G7 | A member cancels a booking of their own, and of nobody else. | terms |
| G8 | A booking can be cancelled until two hours before the start of the class. | query, but a stack can refuse it |
| G9 | A member sees their bookings that are not cancelled, with the class and its start, in the order in which they booked. | terms |
| G10 | A trainer sees who has booked the classes that they give, and no other classes. | no: the way from a booking to the trainer has two steps |
| G11 | A receptionist adds a class. | terms |
| G12 | A receptionist changes the places of a class, but never to fewer than its bookings. | terms |
| G13 | A trainer never gives two classes at the same time, also not a part of the time. | query, but a stack can refuse it |
| G14 | A receptionist registers a member. Two members never have the same email. | terms |
| G15 | A receptionist finds a member by a part of the name or of the email. | terms |
| G16 | A cancelled booking makes its place free. It stays as history. | terms |

Prediction: 10 with terms, 4 with a query, 2 not.

## Results

The prediction was right for each requirement. On the reference engine 14 of 16 requirements work, 20 of 22 scenarios:

| | Requirements |
|---|---|
| With the terms | G2, G3, G4, G7, G9, G11, G12, G14, G15, G16 |
| With a query by hand | G5, G6, G8, G13 |
| Not possible | G1 (columns right; old classes too, and by name, not by start), G10 (no page is made) |

In React + Bun, 9 of the 16 run: G2 to G7, G9, G15, G16. The translation to SQL has no durations (G8, G13), and the
stack does not make forms for G11, G12 and G14 yet. The application was built without the rules of G8 and G13. Spring + Vaadin was not tried.

Changes after the first run, none in a program or a vocabulary:

- The model: a prefix for the queries. For the stack: an own property for the name and the account of a trainer, a number in each name of the data.
- The expected results: the first run gave 15 of 22. The comparison also read the inputs (3 scenarios). Two
  refusals had the right effect, but their text was in another place than expected (G12, G14).
- UC-007 for the list of members, and UC-004 without a page.

Not predicted:

- `Rules.java` stopped at an activity without an object ("Add class"), so there was no text. It was corrected after the measurement.
- The profile has one property for the account of all people, and a stack wants one for each kind of person.
- The application has the real time, the scenarios have a fixed one. No earlier rule depended on the time. For the
  test, the time of a copy was fixed, and its test helper was corrected: it read every later time as "now".

Limit: the same author wrote the requirements, the model and the generators, and knew what the generators can do.

## After the test

With new terms for durations, planned times and values of other things, G5, G6, G8 and G13 need no query, and G1 is right.
G10 is still missing. In React + Bun, 12 of the 16 requirements run: all but G10 and the forms (G11, G12, G14). The rule of
G13 is active there, but no action there can break it, because adding a class needs a form.

# EU-Rent: rules that somebody else wrote

EU-Rent is the car rental company of the SBVR specification of the OMG. Its rules are published in
["Business rules for EU-Rent"](https://kdmanalytics.com/sbvr/rules.pdf) (SBVR, E.2.2.2). This list has **every** rule of that
document, in its sequence and in our words. Nothing was left out because it is difficult.

The predictions were written before the model, with the vocabularies and the programs of commit bfc776f, which stay as they are.
**terms**: the terms of the vocabularies, or a plain SHACL limit of a value. **query**: a person writes a query in the domain
model. **no**: not possible as a rule of the domain model.

| Id | Rule | Prediction | Why |
|---|---|---|---|
| R1 | A rental has exactly one requested car group. | terms | |
| R2 | A rental has exactly one rental period. | terms | |
| R3 | A rental has exactly one return branch. | terms | |
| R4 | The planned pick-up of an advance rental is after its booking. | query | only for one sort of rental |
| R5 | A rental is open only if its estimated charge is on a credit card of the renter. | query | if ... then |
| R6 | The charge of a rental is in the business currency of the rental. | query | two values are equal |
| R7 | If the renter asks for another currency, the charge is converted to it. | no | a calculation that needs a rate |
| R8 | A cash rental gets the lowest of its prices. | no | prices at different times |
| R9 | A lower price because of a price change replaces the lowest price. | no | what happens at a change |
| R10 | A new price because of another car group or duration replaces the lowest price. | no | what happens at a change |
| R11 | The lowest price does not change after the return. | no | what does not happen after a time |
| R12 | A rental is open only if none of its drivers is barred. | query | if ... then |
| R13 | Each driver of a rental is qualified. | query | a value of another thing must be true |
| R14 | At the return, the local area of the return branch owns the car (not for an international outward rental). | no | an activity changes a value of another thing |
| R15 | An international inward rental ends in the country where the car is registered. | query | if ... then, equal |
| R16 | The car of an open rental that is not international inward belongs to the local area of the pick-up branch. | query | if ... then, equal |
| R17 | A return after the grace period has a late return charge. | query | if ... then |
| R18 | A return at another place than the return branch has a location penalty charge. | query | if ... then |
| R19 | The car of an assigned rental is stored at the pick-up branch. | query | if ... then, equal |
| R20 | At the start of a rental, the tank of the car is full. | no | a value of another thing at one moment |
| R21 | A points rental is booked at least 5 days before its planned start. | query | only for one sort of rental |
| R22 | The renter of a points rental is a club member. | query | if ... then |
| R23 | The start of a reserved rental is in the future when it is booked. | terms | |
| R24 | A rental takes at most 90 days. | query | "at least so much earlier" has a term, "at most" has not |
| R25 | Two rentals of one renter do not overlap. | query | the term needs minutes, not an end |
| R26 | A car in need of service (over 5000 miles) has a planned service. | query | if ... then |
| R27 | The service reading of a car is at most 5500 miles. | terms | |
| R28 | An open rental with a car in need of service or repair has a car exchange. | query | if ... then |
| R29 | At the end of a transfer, the local area of the branch owns the car. | no | an activity changes a value of another thing |
| R30 | An international return goes to the country where the car is registered. | query | if ... then, equal |
| R31 | At the end of an international return, the local area of the branch owns the car. | no | an activity changes a value of another thing |

Prediction: 5 with terms, 17 with a query, 9 not.

The activities in the text around the rules:

| Id | Activity | Prediction | Why |
|---|---|---|---|
| A1 | A renter books a rental. | terms | |
| A2 | An employee assigns a car to a rental. | terms | |
| A3 | The renter picks up the car: the rental is open. | no | a thing begins and ends, there is nothing between |
| A4 | The renter returns the car. | terms | |
| A5 | The renter changes the return branch until the pick-up. | no | the change has terms, "until" has none |

## Results

**The rules.** Every rule with the prediction "terms" or "query" is in [`cim.ttl`](cim.ttl) as predicted. [`cases.tsv`](cases.tsv) has 43
changes of a correct state, for each rule at least one that breaks it, and for most one that nearly does. They were written before the rules. In all
43 the broken rules are the expected ones, in the first run. The 9 rules with "no" were not tried.

| | Rules | |
|---|---|---|
| Terms or a plain limit | 5 of 31 | R1, R2, R3, R27 are plain SHACL limits; only R23 uses a term for rules |
| A query by hand | 17 of 31 | 19 queries: R12 and R13 have two each |
| Not | 9 of 31 | |

Of the 17 queries, 14 say that a rule is only for some things, or that two values are equal, or that something must exist:
"if ... then" is what the terms do not have. The other three are R13 (a value of another thing), R24 and R25 (a duration, two periods).

The translation to SQL takes all 20 queries, but only if a rental has at most one additional driver: it has no
properties with several values. The SQL was not run.

**The activities.**

| Id | Result |
|---|---|
| A1 book | **The prediction was wrong.** The generator stopped at the credit card, for a small reason. Behind it were two errors that it did not report: the person who books became also the additional driver, and the form asked for values of later (picked up at, late return charge). |
| A2 assign | An action, but also possible after the pick-up. |
| A3 pick up | Not tried |
| A4 return | An action. It asks for no place, so R18 cannot be found. |
| A5 change until the pick-up | Not tried |

After the measurement, the generator stops if a thing has two links to the person who does the activity. It still asks for the
values of later. There are no pages, because the profile has none, and no application was built.

Limits: the same person wrote the model, the cases and the generators; only the rules are from somebody else. Some words
are read simply: "qualified" is one value, and the business currency is that of the country of the pick-up branch.

## After the test: "if ... then"

With `rul:if` and its comparisons, 15 of the 17 rules need no query any more. R24 (at most 90 days) and R25 (two periods that overlap) still do.
So 20 of the 31 rules have terms or a plain limit now. The queries by hand are the reference in
[`eu-rent-rules-by-hand.ttl`](../test/models/eu-rent-rules-by-hand.ttl): on 250 random data sets the generated ones find the same. The translation to
SQL still takes all queries, with at most one additional driver. EU-Rent is not a fair test of these terms any more, because they were made for it:
see [`blood/`](../blood/rules.md).

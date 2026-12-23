# The predictions for the views

Written before reading the other views: UC-004, UC-005 and UC-007 of the tutorial, and the views of the Pet Clinic in
`app-model/`. The generator is frozen. It was developed with only Search Catalog and Return Book.

- My Loans, the active ones (UC-004): the columns are right.
- My loan history (UC-004): a gap. Nothing says "only the ended ones".
- Active Loans of the librarian (UC-005): a gap. A look-up has no state, so it also shows the returned loans.
- Members (UC-007): name and email are right; the user name is missing, because the account is not in the domain.
- Pet Clinic: simple lists are right. A page for one thing with its parts (an owner, their pets and visits) is a gap: there is no rule.
- The order is the weakest rule. A history probably starts with the newest.

## What happened

The gaps were as predicted. Two predictions were too good. "Simple lists are right" was wrong for the owners of the Pet
Clinic: the first and the last name stood next to the full name, the search was too wide, and the project sorts with regard to
upper and lower case. And the list of my loans also shows the time of return, because it holds the returned loans too.

The first of these led to a new rule: a calculated value takes the place of its parts.

After this test, the generator got `act:objectIs` and the exceptions of the profile. They close the gaps of the loans and of
the search. They were written after a look at these views, so these views do not test them.

# From the domain to the application model

**An experiment, not a finished demo.** The question: must a person write the application model of
[`app-model/`](https://github.com/almilo/software-that-knows/tree/0343dfc191b01702b9c3d70668313138f4a41f2f/app-model),
or can a program derive it from a model of the domain?

| Level | What it says | File | Who writes it |
| --- | --- | --- | --- |
| Domain (CIM) | What is true in a library, also with paper cards | [`book-library/cim.ttl`](book-library/cim.ttl) | A person |
| Profile | What this application decides: accounts, roles, texts | [`book-library/profile.ttl`](book-library/profile.ttl) | A person |
| Application (PIM) | Actions, their effect, who can do them, and the two views | [`book-library/pim.ttl`](book-library/pim.ttl) | [`Generate.java`](Generate.java) |
| Rest | Accounts, use cases, packages, quoted sources | [`book-library/rest.ttl`](book-library/rest.ttl) | A person: **not derived yet** |

The generators of `app-model/` then make the applications (React + Bun, Spring Boot + Vaadin) from the last three parts and
the domain. They did not change.

## An example

The domain says that a member ends a loan of their own:

```turtle
lib:returnedAt rdfs:subPropertyOf prov:invalidatedAtTime .
lib:Returning act:performer lib:Member ; act:object lib:Loan ; act:performerIs lib:member ; act:ends lib:Loan .
```

The generator writes the action, with this effect and a state that lets a loan end only once:

```sparql
INSERT { $this lib:returnedAt $now } WHERE { }
```

It has one rule for each kind of change: a thing **begins**, a thing **ends**, a thing **changes**. When it has no rule, it
stops. When a part has no source, it says so.

## The views

A look-up is an activity too: it changes nothing. "Members and librarians search the catalog" gives the catalog. An activity
that changes something needs a place to choose its object: if no look-up shows it, it gets a page, as the return of a book.

The rest follows from the domain:

- **Columns:** what is known of the thing. Not what is the same in each row (the member, in "my loans"; the time of return, in
  loans that are not returned). A link is shown by what a person knows the other thing by (`act:knownBy`: title and author). A
  calculated value takes the place of its parts (available copies for copies).
- **Order:** by the begin; without one, by what a person knows it by, and then by its key (`owl:hasKey`).
- **Search:** in every text of the thing.

A look-up can be about the ongoing things only, or about those that ended (`act:objectIs`): the active loans, and the history.

The profile has the name of a page and its texts. The two views have the same columns, order, search, roles and actions as those written by hand.

Some choices are design and do not follow from the domain. For them the profile has a few terms, for the exceptions only: where
a search looks, if it starts at the first letter, if upper and lower case count, if the newest comes first, and what to leave out.

Four more pages of the Book Library are generated and run in both stacks, with nothing written by hand for them but their
activity, name and texts, their use case and, for Vaadin, two names of types ([`test/models/`](test/models/)): my active
loans, my history, all active loans, the members.

## The rules, and the domain in words

The domain can have its own word for a state: `lib:Active act:stateOf lib:Loan ; act:means act:Ongoing`. The sentences and the
application model then use "active". Without a word, they say "not returned".

The common rules of a domain have terms of their own ([`vocabulary/rules.ttl`](vocabulary/rules.ttl)):

```turtle
lib:LoanLimit a rul:Rule ; rul:atMost 5 ; rul:of lib:Loan ; rul:per ( lib:member ) ; rul:which act:Ongoing .
```

[`Rules.java`](Rules.java) reads a rule once and writes two things: its query
([`book-library/rules.ttl`](book-library/rules.ttl)) and its sentence, "A member has at most 5 active loans."
So the two cannot come from different sources. The sentences are part of [`book-library/domain.md`](book-library/domain.md),
the whole domain model as text, for a person who does not read Turtle.

- 10 of the 11 rules of the test models and the Book Library fit, and both calculated values. The check digit of an ISBN does
  not: it stays a query, and the text shows the query with a warning.
- On 250 random data sets for each model, each generated query finds the same things as the query that a person wrote.
- The query of a rule reads a value for its message only if the message of the profile shows it. So the database can check a
  rule about one row itself. `check.sh` compares the generated tables and checks with those from the published model.
- Without any one statement of the model the text is different, except for those in [`test/hidden.txt`](test/hidden.txt).

## A domain that the generators had not seen

[`gym/`](gym/requirements.md): classes, bookings, trainers. The requirements, the expected results and a prediction came
first, and the programs were frozen. Of 16 requirements, 10 work with the terms, 4 with a query by hand and 2 not. In React +
Bun, 9 run.

After that test, the vocabularies got what was missing most, and the gym has no query by hand any more:

- a comparison with a value of another thing, and a duration: a booking is cancelled at least 2 hours before the start of its class;
- things that take place at a planned time (`act:takesPlaceAt`, `act:takesMinutes`): two of them never overlap, and a page can show only those that are still ahead, the soonest first.

21 of 22 scenarios are right now, and the pages and actions without a form run in React + Bun with every rule. The gym is not a
fair test any more. The engine, the translation to SQL and the runtime of React + Bun did not know durations, or the time now
for a page: [`app-model.patch`](app-model.patch) adds them to the checkout in `.work/`, not to `app-model/` itself. A page that
depends on the time now does not run in Spring + Vaadin yet (not tried).

## Rules that somebody else wrote

[`eu-rent/`](eu-rent/rules.md): all 31 rules of EU-Rent, the car rental company of the SBVR specification. 5 fit the terms or a
plain limit, 17 need a query by hand, 9 are not rules of a state (prices over time, or an activity that changes another thing).
So the terms fitted the domains that they were made for much better than this one. What was missing most was "if ... then":

```turtle
eu:R22 a rul:Rule ; rul:if ( [ rul:value eu:payment ; rul:is "points" ] ) ;
  rul:value ( eu:renter eu:clubMember ) ; rul:is true .
```

"For each rental: if Payment is "points", then Club member of the Renter is yes." It says what is true, not what to do: conditions that are all true, and one
conclusion. There is no "or", no "else" and no rule in a rule. With it, 15 of the 17 queries are not needed any more.

[`blood/`](blood/rules.md) is the fair test of that: a law, the rules for blood donors in the EU, with the terms frozen. 6 of 40 rules fit the terms, 27 need a
query, 7 cannot be checked. What is missing there is one pattern: no illness, vaccination or other thing of the same person in a period before.

In EU-Rent, booking a rental does not work: the generator cannot see which of the drivers books, and which values are known only later.

## The vocabulary, and PROV-O

[`vocabulary/activity.ttl`](vocabulary/activity.ttl) has the terms of an activity. Most of them exist in
[PROV-O](https://www.w3.org/TR/prov-o/), but `act:` speaks about kinds ("a borrowing begins a loan") and PROV-O about facts
("this borrowing generated this loan"). So they are not declared equal: `act:inProv` names the PROV-O relation of each term
once, and [`vocabulary/toProv.ru`](vocabulary/toProv.ru) writes it as OWL. The times use PROV-O directly. `act:changes`,
`act:performerIs` and `act:NotAfterBegin` have no equal there.

OntoUML and gUFO are near too («creation», «termination», «begin», «end»), but gUFO has one relation for every participant,
so it does not tell the performer from the object.

## Run it

```bash
./check.sh            # about one minute: Java 25, Maven
./check.sh --stacks   # also the two applications: Docker, Bun, Google Chrome
```

`app-model/` is on another branch. The script checks out its commit into `.work/`.

## Results

| Check | Result |
| --- | --- |
| Borrow Book, Return Book, Add Pet, on changed rules | 50 of 50 |
| Edit Book, Edit Member, Edit Owner, Edit Pet | 22 of 22 |
| Add Book, Create Member, Register Owner, Book Visit | 21 of 24: the three gaps below |
| The Book Library with its real rules: the project's tests of the model | 36 of 36 |
| Four more pages: a stack gives the rows of the reference engine | 4 scenarios in each stack |
| The two views, compared with those of the project | the same |
| React + Bun, with browser tests | 47 of 47 |
| Spring Boot + Vaadin, without browser tests | 60 of 60 |

## What is missing

- **Create Member makes a member without an account.** The domain does not mention accounts, and the generator does not notice.
- Register Owner accepts a name of only spaces, and Book Visit does not offer today as its date.
- An edit form starts empty: `app:` has no term for the current value. The generators of the stacks do not accept these edit actions yet.
- A message depends on the rule only. A librarian who changes a title can read a text that is for a member.
- The terms for the rules were made with the rules of these domains in view.
- The text is correct but stiff ("Returned of a loan is not before Borrowed"), only in English, and makes plurals by simple rules. A pattern stays a regular expression.
- No person has tested yet if the text is easier to review than a specification.
- The sources are those of the whole action, not of each statement. The generated access rules have none.
- The author of the generator also wrote the domain models and most of the tests, and the actions are simple.
- With three of the exceptions, the list of owners of the Pet Clinic has the columns, order and search of the project, but not the pets of each owner.
- There is no rule for a page about one thing with its parts (an owner, their pets, their visits), for a joined column (all the pets of an owner) or for an action that is not on a row (a new owner).
- The rule for a calculated value was added after a look at the Pet Clinic, so the Pet Clinic does not test it.
- The user name of a member (FR-013) is missing in a list of members: the account is not in the domain.

[`experiments/`](experiments/) has the conventions that came before the generator, and the predictions written before three of the runs.

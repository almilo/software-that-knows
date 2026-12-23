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

The profile has the name of a page and its texts. The two views have the same columns, order, search, roles and actions as those written by hand.

With the same rules, other views are only partly right ([`test/more-views.tsv`](test/more-views.tsv)): see below.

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
| The two views, compared with those of the project | the same |
| React + Bun, with browser tests | 43 of 43 |
| Spring Boot + Vaadin, without browser tests | 56 of 56 |

## What is missing

- **Create Member makes a member without an account.** The domain does not mention accounts, and the generator does not notice.
- Register Owner accepts a name of only spaces, and Book Visit does not offer today as its date.
- An edit form starts empty: `app:` has no term for the current value. The generators of the stacks do not accept these edit actions yet.
- A message depends on the rule only. A librarian who changes a title can read a text that is for a member.
- The rules and the calculated values are still SPARQL. Nothing checks that the comment of a rule says the same as its query.
- The sources are those of the whole action, not of each statement. The generated access rules have none.
- The author of the generator also wrote the domain models and most of the tests, and the actions are simple.
- **A look-up has no state.** The active loans of the librarian (FR-008) also show the returned ones, and "my loans" cannot tell the active loans from the history.
- The search is too wide for the Pet Clinic: it looks in the address and the telephone too, and the project only in the last name, from its start.
- The project sorts the owners with regard to upper and lower case, the generator without.
- There is no rule for a page about one thing with its parts (an owner, their pets, their visits), for a joined column (all the pets of an owner) or for an action that is not on a row (a new owner).
- The rule for a calculated value was added after a look at the Pet Clinic, so the Pet Clinic does not test it.
- The user name of a member (FR-013) is missing in a list of members: the account is not in the domain.

[`experiments/`](experiments/) has the conventions that came before the generator, and the predictions written before three of the runs.

# From the domain to the application model

**An experiment, not a finished demo.** The question: must a person write the application model of
[`app-model/`](https://github.com/almilo/software-that-knows/tree/0343dfc191b01702b9c3d70668313138f4a41f2f/app-model),
or can a program derive it from a model of the domain?

| Level | What it says | File | Who writes it |
| --- | --- | --- | --- |
| Domain (CIM) | What is true in a library, also with paper cards | [`book-library/cim.ttl`](book-library/cim.ttl) | A person |
| Profile | What this application decides: accounts, roles, texts | [`book-library/profile.ttl`](book-library/profile.ttl) | A person |
| Application (PIM) | Actions, their effect, who can do them | [`book-library/pim.ttl`](book-library/pim.ttl) | [`Generate.java`](Generate.java) |
| Rest | Views, accounts, unique values, use cases, quoted sources | [`book-library/rest.ttl`](book-library/rest.ttl) | A person: **not derived yet** |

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
- The views are not derived.

[`experiments/`](experiments/) has the conventions that came before the generator, and the predictions written before two of the runs.

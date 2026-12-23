# Conventions: from a domain model to an application model

They are the same for every domain.

1. Each `act:Activity` becomes one `app:Action`, with the same label. Its `act:object` is the target.
2. The action fills the thing that the activity begins: each required property gets the value of the same kind that is
   known at the action: the object, the performer, or the time.
3. A person signs in with an account. The account has a role, and each kind of person is one role. Only the role of the
   performer can do the action.
4. A performer has a record of their own, linked to the account. An account with the right role but without this record
   is an error of the call, not a result for the person.
5. A rule of the domain stays an invariant. The application model does not write it again: it only adds the message for
   the person. The message is one short sentence in the second person, and names the object if the rule gives its title.
6. After an action, the application confirms it in one short sentence in the second person that names the object.
7. A person can read what the domain says they can look at. An account can read itself, and the records that belong to it.
8. The kinds of thing in the domain are stored. The account is owned by another part of the system.

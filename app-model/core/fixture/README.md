# The fixture of the core

The smallest knowledge model that uses every part of the application vocabulary that a domain uses:
entities, an external account, a derived value, states, invariants, roles with access to rows,
actions, views and use cases. It is not a domain. Its names are neutral, so the tests of the core
and of each stack generator need no domain.

| File | What it holds |
| --- | --- |
| [`model.ttl`](model.ttl) | The knowledge model |
| [`data.ttl`](data.ttl) | The test data |
| [`scenarios.ttl`](scenarios.ttl) | The scenarios: steps on the test data |
| [`scenarios.expected.txt`](scenarios.expected.txt) | The results that the engine must give (`FixtureTest`) |

## Requirements

The knowledge model quotes these requirements as its sources, also for single statements of its views and
actions (RDF 1.2 annotations). The `Comparison` shows them, and `ComparisonTest` checks it.

- **R-1 Find Item.** A person finds an item by a part of its title or code, and sees how many
  units are free.
- **R-2 Take Item.** A holder takes one free unit of an item; a holder has at most two open holds.
- **R-3 Release Item.** A holder releases an open hold of their own; the unit is free again.
- **R-4 Accounts.** A person signs in with an account, as a holder or as a keeper. A keeper takes
  no item.

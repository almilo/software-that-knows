# The second fixture of the core: forms, without sign-in

The smallest knowledge model that uses the parts of the application vocabulary that
[`../fixture`](../fixture/README.md) does not use: an application without sign-in, a search by the
beginning of a value, details of one row with the rows that belong to it, and actions with a form.
It is not a domain. Its names are neutral.

| File | What it holds |
| --- | --- |
| [`model.ttl`](model.ttl) | The knowledge model |
| [`data.ttl`](data.ttl) | The test data |
| [`scenarios.ttl`](scenarios.ttl) | The scenarios: steps on the test data |
| [`scenarios.expected.txt`](scenarios.expected.txt) | The results that the engine must give (`FormsFixtureTest`) |

## Requirements

The knowledge model quotes these requirements as its sources.

- **R-1 Find Holder.** A person finds a holder by the beginning of the last name, and sees the
  items of each. One match opens its page; no match gives a message.
- **R-2 See Holder.** One page shows a holder, the items by title, and the checks of each item by date.
- **R-3 Register Holder.** A person registers a holder with a first name and a last name of at
  most 20 characters.
- **R-4 Add Item.** A person adds an item to a holder with a title, the date it was acquired and a
  kind. A holder has no two items with the same title, and the date is not in the future.
- **R-5 Record Check.** A person records a check of an item with a date, which is today at first,
  and a remark. The form shows the earlier checks.
- **R-6 No Accounts.** Every person can use every page.
- **R-7 Rename Holder.** A person changes the name of a holder.

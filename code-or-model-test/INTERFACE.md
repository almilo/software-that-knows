# The interface
Write `app.ts` for Bun, with the data in SQLite (`bun:sqlite`, in memory). There is no web page: another program calls these functions and shows the results. It must be able to call them in this form.

```ts
export interface Data {               // the stored data at the start; it may be older than the application
  accounts: { id: string; username: string; role: "MEMBER" | "LIBRARIAN" }[];
  members:  { id: string; accountId: string; name: string; email: string }[];
  books:    { id: string; title: string; author: string; isbn: string; copies: number }[];
  loans:    { id: string; bookId: string; memberId: string; borrowedAt: string; returnedAt: string | null }[]; // "2026-10-10T12:00:00"
}
export interface CatalogRow { bookId: string; title: string; author: string; isbn: string; availableCopies: number }
export interface LoanRow { loanId: string; title: string; author: string; borrowedAt: string }
export interface List<R> { rows: R[]; message: string | null }   // rows in the order of the screen; the message that the screen shows in place of rows, or null
export interface Result { done: boolean; messages: string[] }     // done: the data was changed; the messages for the person, in both cases

export function createApp(data: Data): {
  searchCatalog(accountId: string, term: string, now: string): List<CatalogRow>;   // UC-001; the term is "" when the catalog opens
  borrow(accountId: string, bookId: string, now: string): Result;                  // UC-002
  returnList(accountId: string, now: string): List<LoanRow>;                       // UC-003, step 2
  returnBook(accountId: string, loanId: string, now: string): Result;              // UC-003, steps 3 to 5
  loans(): Data["loans"];                                                          // all stored loans, for the tests
};
```
Throw an `Error` when the person may not do this or see this, or when the row is not there for this person. `now` is the date and time of the call.

import { Database } from "bun:sqlite";

export interface Data {
  accounts: { id: string; username: string; role: "MEMBER" | "LIBRARIAN" }[];
  members: { id: string; accountId: string; name: string; email: string }[];
  books: { id: string; title: string; author: string; isbn: string; copies: number }[];
  loans: { id: string; bookId: string; memberId: string; borrowedAt: string; returnedAt: string | null }[];
}
export interface CatalogRow { bookId: string; title: string; author: string; isbn: string; availableCopies: number }
export interface LoanRow { loanId: string; title: string; author: string; borrowedAt: string }
export interface List<R> { rows: R[]; message: string | null }
export interface Result { done: boolean; messages: string[] }

type Account = Data["accounts"][number];
type Loan = Data["loans"][number];

const LOAN_LIMIT = 3; // UC-002 BR-003
const LOAN_PERIOD_MS = 21 * 24 * 60 * 60 * 1000; // UC-002 BR-004

// The stored data may be older than the application and break the rules of today (more active loans than the limit,
// more loans than copies, ...). So the business rules are checked on each change, not by the schema.
const SCHEMA = `
  CREATE TABLE app_user (id TEXT PRIMARY KEY, username TEXT NOT NULL, role TEXT NOT NULL);
  CREATE TABLE member (id TEXT PRIMARY KEY, user_id TEXT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL);
  CREATE TABLE book (id TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, isbn TEXT NOT NULL,
                     copies INTEGER NOT NULL);
  CREATE TABLE loan (id TEXT PRIMARY KEY, book_id TEXT NOT NULL, member_id TEXT NOT NULL,
                     borrowed_at TEXT NOT NULL, returned_at TEXT);
  CREATE INDEX member_user ON member (user_id);
  CREATE INDEX loan_active_book ON loan (book_id) WHERE returned_at IS NULL;
  CREATE INDEX loan_active_member ON loan (member_id) WHERE returned_at IS NULL;
`;

// UC-001 BR-003; never below 0, also when old data holds more active loans than copies.
const CATALOG = `
  SELECT b.id AS bookId, b.title, b.author, b.isbn,
         MAX(0, b.copies - (SELECT COUNT(*) FROM loan l WHERE l.book_id = b.id AND l.returned_at IS NULL))
           AS availableCopies
  FROM book b`;

// Alphabetical order that ignores upper and lower case but keeps accents apart (UC-001 BR-004).
const alphabetical = new Intl.Collator("en", { sensitivity: "accent" }).compare;

type BookOrder = Pick<CatalogRow, "title" | "author" | "isbn">;
const byCatalogOrder = (a: BookOrder, b: BookOrder) =>
  alphabetical(a.title, b.title) ||
  alphabetical(a.author, b.author) ||
  (a.isbn < b.isbn ? -1 : a.isbn > b.isbn ? 1 : 0);

// The times have no zone; read as UTC, every day has 24 hours.
const millis = (dateTime: string) => Date.parse(`${dateTime}Z`);
const isOverdue = (borrowedAt: string, now: string) => millis(now) - millis(borrowedAt) > LOAN_PERIOD_MS;

const ignoreCase = (text: string) => text.normalize("NFC").toUpperCase();

export function createApp(data: Data) {
  const db = new Database(":memory:");
  db.exec(SCHEMA);
  db.transaction(() => {
    const user = db.query("INSERT INTO app_user VALUES (?, ?, ?)");
    for (const a of data.accounts) user.run(a.id, a.username, a.role);
    const member = db.query("INSERT INTO member VALUES (?, ?, ?, ?)");
    for (const m of data.members) member.run(m.id, m.accountId, m.name, m.email);
    const book = db.query("INSERT INTO book VALUES (?, ?, ?, ?, ?)");
    for (const b of data.books) book.run(b.id, b.title, b.author, b.isbn, b.copies);
    for (const l of data.loans) insertLoan(l);
  })();

  function insertLoan(l: Loan) {
    db.query("INSERT INTO loan VALUES (?, ?, ?, ?, ?)")
      .run(l.id, l.bookId, l.memberId, l.borrowedAt, l.returnedAt ?? null);
  }

  /** NFR-003: every screen needs a signed-in account. */
  function requireAccount(accountId: string): Account {
    const account = db.query<Account, [string]>("SELECT id, username, role FROM app_user WHERE id = ?").get(accountId);
    if (!account) throw new Error("Not signed in.");
    return account;
  }

  /** NFR-005: borrowing and returning are for members only. Gives the member id, or null without a member record. */
  function requireMemberRole(accountId: string): string | null {
    if (requireAccount(accountId).role !== "MEMBER") throw new Error("Access denied.");
    return db.query<{ id: string }, [string]>("SELECT id FROM member WHERE user_id = ?").get(accountId)?.id ?? null;
  }

  return {
    searchCatalog(accountId: string, term: string, _now: string): List<CatalogRow> {
      requireAccount(accountId);
      const books = db.query<CatalogRow, []>(CATALOG).all();
      if (books.length === 0) return { rows: [], message: "The catalog contains no books yet." };

      const words = ignoreCase(term).split(/\s+/).filter((word) => word !== ""); // no words: all books (BR-002)
      const rows = books
        .filter((b) => {
          const fields = [b.title, b.author, b.isbn].map(ignoreCase);
          return words.every((word) => fields.some((field) => field.includes(word)));
        })
        .sort(byCatalogOrder);
      return { rows, message: rows.length === 0 ? "No books match your search." : null };
    },

    borrow(accountId: string, bookId: string, now: string): Result {
      const memberId = requireMemberRole(accountId);
      if (memberId === null) throw new Error("The account has no member record."); // OQ-017
      const book = db.query<CatalogRow, [string]>(`${CATALOG} WHERE b.id = ?`).get(bookId);
      if (!book) throw new Error("Book not found.");

      const refuse = (message: string): Result => ({ done: false, messages: [message] });
      if (book.availableCopies === 0) return refuse(`All copies of ${book.title} are on loan.`);
      const active = db
        .query<{ bookId: string; borrowedAt: string }, [string]>(
          "SELECT book_id AS bookId, borrowed_at AS borrowedAt FROM loan WHERE member_id = ? AND returned_at IS NULL",
        )
        .all(memberId);
      if (active.some((l) => l.bookId === bookId)) return refuse(`You already have ${book.title} at home.`);
      if (active.some((l) => isOverdue(l.borrowedAt, now))) return refuse("Return your overdue books first.");
      if (active.length >= LOAN_LIMIT) {
        return refuse("You have reached the limit of three books. Return one before you borrow another.");
      }

      insertLoan({ id: crypto.randomUUID(), bookId, memberId, borrowedAt: now, returnedAt: null });
      return { done: true, messages: [`You borrowed ${book.title}.`] };
    },

    returnList(accountId: string, _now: string): List<LoanRow> {
      // UC-003 does not require a member record: without one there is no active loan (A1).
      const memberId = requireMemberRole(accountId);
      const rows = db
        .query<LoanRow & { isbn: string }, [string | null]>(
          `SELECT l.id AS loanId, b.title, b.author, b.isbn, l.borrowed_at AS borrowedAt
           FROM loan l JOIN book b ON b.id = l.book_id
           WHERE l.member_id = ? AND l.returned_at IS NULL
           ORDER BY l.rowid`,
        )
        .all(memberId)
        .sort((a, b) => millis(a.borrowedAt) - millis(b.borrowedAt) || byCatalogOrder(a, b))
        .map(({ isbn: _isbn, ...row }) => row);
      return { rows, message: rows.length === 0 ? "You have no books at home." : null };
    },

    returnBook(accountId: string, loanId: string, now: string): Result {
      const memberId = requireMemberRole(accountId);
      const loan = db
        .query<{ title: string; borrowedAt: string }, [string, string | null]>(
          `SELECT b.title, l.borrowed_at AS borrowedAt
           FROM loan l JOIN book b ON b.id = l.book_id
           WHERE l.id = ? AND l.member_id = ? AND l.returned_at IS NULL`,
        )
        .get(loanId, memberId);
      if (!loan) throw new Error("Active loan not found."); // also for the loan of another member (BR-002)
      if (now < loan.borrowedAt) throw new Error("The return must not be before the borrowing.");

      db.query("UPDATE loan SET returned_at = ? WHERE id = ?").run(now, loanId);
      return { done: true, messages: [`You returned ${loan.title}.`] };
    },

    loans(): Loan[] {
      return db
        .query<Loan, []>(
          `SELECT id, book_id AS bookId, member_id AS memberId, borrowed_at AS borrowedAt, returned_at AS returnedAt
           FROM loan ORDER BY rowid`,
        )
        .all();
    },
  };
}

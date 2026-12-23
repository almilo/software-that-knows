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
type BookKey = Pick<CatalogRow, "title" | "author" | "isbn">;

const LOAN_LIMIT = 3; // UC-002 BR-003
const LOAN_PERIOD_MS = 21 * 24 * 60 * 60 * 1000; // UC-002 BR-004

// The entity constraints on loans are checked by the use cases, not by the schema:
// stored data may be older than the rules and must still load.
const SCHEMA = `
  CREATE TABLE app_user (id TEXT PRIMARY KEY, username TEXT NOT NULL, role TEXT NOT NULL);
  CREATE TABLE member (id TEXT PRIMARY KEY, user_id TEXT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL);
  CREATE TABLE book (id TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, isbn TEXT NOT NULL, copies INTEGER NOT NULL);
  CREATE TABLE loan (
    seq INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE,
    book_id TEXT NOT NULL, member_id TEXT NOT NULL, borrowed_at TEXT NOT NULL, returned_at TEXT);
  CREATE INDEX member_user ON member (user_id);
  CREATE INDEX loan_active_book ON loan (book_id) WHERE returned_at IS NULL;
  CREATE INDEX loan_active_member ON loan (member_id) WHERE returned_at IS NULL;
`;

// UC-001 BR-003; older data can hold more active loans than copies, which still shows 0.
const SELECT_CATALOG = `
  SELECT b.id AS bookId, b.title, b.author, b.isbn,
    max(0, b.copies - (SELECT count(*) FROM loan l WHERE l.book_id = b.id AND l.returned_at IS NULL)) AS availableCopies
  FROM book b`;

// Alphabetical order that ignores case but not accents (UC-001 BR-004).
const alphabetical = new Intl.Collator("en", { sensitivity: "accent" });

function compareBooks(a: BookKey, b: BookKey): number {
  return alphabetical.compare(a.title, b.title)
    || alphabetical.compare(a.author, b.author)
    || (a.isbn < b.isbn ? -1 : a.isbn > b.isbn ? 1 : 0);
}

// SQLite's lower() and LIKE ignore case for ASCII only, so the match is done here.
// Final sigma is the one letter whose lower case depends on its position.
function fold(text: string): string {
  return text.normalize("NFC").toLowerCase().replaceAll("ς", "σ");
}

// The timestamps carry no time zone. Reading them as UTC makes every day 24 hours long,
// whatever the time zone of the server.
function time(timestamp: string): number {
  return Date.parse(/(Z|[+-]\d\d:?\d\d)$/.test(timestamp) ? timestamp : `${timestamp}Z`);
}

export function createApp(data: Data) {
  const db = new Database(":memory:");
  db.exec(SCHEMA);

  db.transaction(() => {
    const account = db.query("INSERT INTO app_user (id, username, role) VALUES (?, ?, ?)");
    for (const a of data.accounts) account.run(a.id, a.username, a.role);
    const member = db.query("INSERT INTO member (id, user_id, name, email) VALUES (?, ?, ?, ?)");
    for (const m of data.members) member.run(m.id, m.accountId, m.name, m.email);
    const book = db.query("INSERT INTO book (id, title, author, isbn, copies) VALUES (?, ?, ?, ?, ?)");
    for (const b of data.books) book.run(b.id, b.title, b.author, b.isbn, b.copies);
    for (const l of data.loans) insertLoan(l.id, l.bookId, l.memberId, l.borrowedAt, l.returnedAt);
  })();

  function insertLoan(id: string, bookId: string, memberId: string, borrowedAt: string, returnedAt: string | null) {
    db.query("INSERT INTO loan (id, book_id, member_id, borrowed_at, returned_at) VALUES (?, ?, ?, ?, ?)")
      .run(id, bookId, memberId, borrowedAt, returnedAt);
  }

  function nextLoanId(): string {
    const exists = db.query("SELECT 1 FROM loan WHERE id = ?");
    let n = db.query<{ n: number }, []>("SELECT coalesce(max(seq), 0) + 1 AS n FROM loan").get()!.n;
    while (exists.get(String(n))) n++;
    return String(n);
  }

  // NFR-003
  function requireAccount(accountId: string): Account {
    const account = db.query<Account, [string]>("SELECT id, username, role FROM app_user WHERE id = ?").get(accountId);
    if (!account) throw new Error("Sign-in required");
    return account;
  }

  // NFR-005. Returns the id of the member record, or null when the account has none.
  function requireMemberRole(accountId: string): string | null {
    if (requireAccount(accountId).role !== "MEMBER") throw new Error("Access denied");
    return db.query<{ id: string }, [string]>("SELECT id FROM member WHERE user_id = ?").get(accountId)?.id ?? null;
  }

  function searchCatalog(accountId: string, term: string, _now: string): List<CatalogRow> {
    requireAccount(accountId);
    const books = db.query<CatalogRow, []>(SELECT_CATALOG).all();
    if (books.length === 0) return { rows: [], message: "The catalog contains no books yet." };

    const words = fold(term).split(/\s+/).filter((word) => word !== "");
    const rows = books
      .filter((b) => {
        const fields = [b.title, b.author, b.isbn].map(fold);
        return words.every((word) => fields.some((field) => field.includes(word)));
      })
      .sort(compareBooks);
    return { rows, message: rows.length === 0 ? "No books match your search." : null };
  }

  function borrow(accountId: string, bookId: string, now: string): Result {
    const memberId = requireMemberRole(accountId);
    if (memberId === null) throw new Error("The account has no member record"); // OQ-017
    const book = db.query<CatalogRow, [string]>(`${SELECT_CATALOG} WHERE b.id = ?`).get(bookId);
    if (!book) throw new Error("Book not found");

    const refuse = (message: string): Result => ({ done: false, messages: [message] });
    if (book.availableCopies === 0) return refuse(`All copies of ${book.title} are on loan.`);

    const active = db.query<{ bookId: string; borrowedAt: string }, [string]>(
      "SELECT book_id AS bookId, borrowed_at AS borrowedAt FROM loan WHERE member_id = ? AND returned_at IS NULL").all(memberId);
    if (active.some((l) => l.bookId === bookId)) return refuse(`You already have ${book.title} at home.`);
    if (active.some((l) => time(now) - time(l.borrowedAt) > LOAN_PERIOD_MS)) {
      return refuse("Return your overdue books first.");
    }
    if (active.length >= LOAN_LIMIT) {
      return refuse("You have reached the limit of three books. Return one before you borrow another.");
    }

    insertLoan(nextLoanId(), bookId, memberId, now, null);
    return { done: true, messages: [`You borrowed ${book.title}.`] };
  }

  function activeLoans(memberId: string | null): LoanRow[] {
    const loans = db.query<LoanRow & BookKey, [string | null]>(`
      SELECT l.id AS loanId, b.title, b.author, b.isbn, l.borrowed_at AS borrowedAt
      FROM loan l JOIN book b ON b.id = l.book_id
      WHERE l.member_id = ? AND l.returned_at IS NULL
      ORDER BY l.seq`).all(memberId);
    return loans
      .sort((a, b) => time(a.borrowedAt) - time(b.borrowedAt) || compareBooks(a, b))
      .map(({ loanId, title, author, borrowedAt }) => ({ loanId, title, author, borrowedAt }));
  }

  function returnList(accountId: string, _now: string): List<LoanRow> {
    const rows = activeLoans(requireMemberRole(accountId));
    return { rows, message: rows.length === 0 ? "You have no books at home." : null };
  }

  function returnBook(accountId: string, loanId: string, now: string): Result {
    // UC-003 BR-002: only the member's own active loans can be found here.
    const loan = activeLoans(requireMemberRole(accountId)).find((l) => l.loanId === loanId);
    if (!loan) throw new Error("Active loan not found");
    if (time(now) < time(loan.borrowedAt)) throw new Error("The return must not be before the borrowing");

    db.query("UPDATE loan SET returned_at = ? WHERE id = ?").run(now, loanId);
    return { done: true, messages: [`You returned ${loan.title}.`] };
  }

  function loans(): Data["loans"] {
    return db.query<Data["loans"][number], []>(`
      SELECT id, book_id AS bookId, member_id AS memberId, borrowed_at AS borrowedAt, returned_at AS returnedAt
      FROM loan ORDER BY seq`).all();
  }

  return { searchCatalog, borrow, returnList, returnBook, loans };
}

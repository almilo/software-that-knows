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

/** UC-002 BR-003 */
const LOAN_LIMIT = 3;
/** UC-002 BR-004: 21 times 24 hours */
const LOAN_PERIOD_MS = 21 * 24 * 60 * 60 * 1000;

// The rules on loans (one active loan per book and member, copies not exceeded, return not before
// borrowing) are checked by the operations and not by the schema: the stored data may be older than
// the rules, and it must still load.
const SCHEMA = `
  CREATE TABLE app_user (id TEXT PRIMARY KEY, username TEXT NOT NULL, role TEXT NOT NULL);
  CREATE TABLE member (id TEXT PRIMARY KEY, user_id TEXT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL);
  CREATE TABLE book (id TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, isbn TEXT NOT NULL, copies INTEGER NOT NULL);
  CREATE TABLE loan (seq INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE, book_id TEXT NOT NULL, member_id TEXT NOT NULL,
                     borrowed_at TEXT NOT NULL, returned_at TEXT);
  CREATE INDEX member_user ON member (user_id);
  CREATE INDEX loan_active_book ON loan (book_id) WHERE returned_at IS NULL;
  CREATE INDEX loan_active_member ON loan (member_id) WHERE returned_at IS NULL;
`;

// UC-001 BR-003; never below 0, also when older data has more active loans than copies.
const AVAILABLE = `max(0, b.copies - (SELECT count(*) FROM loan l WHERE l.book_id = b.id AND l.returned_at IS NULL))`;

// SQLite's lower(), LIKE and NOCASE know only ASCII letters, so text is compared here.
const foldCase = (text: string) => text.normalize("NFC").toLowerCase().toUpperCase();
const alphabet = new Intl.Collator("en", { sensitivity: "accent" });

/** UC-001 BR-004 */
type BookKey = Pick<CatalogRow, "title" | "author" | "isbn">;
function byTitleAuthorIsbn(a: BookKey, b: BookKey): number {
  return alphabet.compare(a.title, b.title) || alphabet.compare(a.author, b.author)
    || (a.isbn < b.isbn ? -1 : a.isbn > b.isbn ? 1 : 0);
}

/** Milliseconds of a date and time; without an offset, all values are read in the same zone. */
function instant(dateTime: string): number {
  return Date.parse(/(Z|[+-]\d\d:?\d\d)$/i.test(dateTime) ? dateTime : dateTime + "Z");
}

function requireDateTime(now: string): void {
  if (Number.isNaN(instant(now))) throw new Error(`Not a date and time: ${now}`);
}

export function createApp(data: Data) {
  const db = new Database(":memory:");
  db.exec(SCHEMA);

  const insertLoan = db.query("INSERT INTO loan (id, book_id, member_id, borrowed_at, returned_at) VALUES (?, ?, ?, ?, ?)");
  db.transaction(() => {
    const account = db.query("INSERT INTO app_user VALUES (?, ?, ?)");
    for (const a of data.accounts) account.run(a.id, a.username, a.role);
    const member = db.query("INSERT INTO member VALUES (?, ?, ?, ?)");
    for (const m of data.members) member.run(m.id, m.accountId, m.name, m.email);
    const book = db.query("INSERT INTO book VALUES (?, ?, ?, ?, ?)");
    for (const b of data.books) book.run(b.id, b.title, b.author, b.isbn, b.copies);
    for (const l of data.loans) insertLoan.run(l.id, l.bookId, l.memberId, l.borrowedAt, l.returnedAt ?? null);
  })();

  // Loan ids continue after the highest numeric id.
  let lastLoanId = 0n;
  for (const { id } of data.loans) if (/^\d+$/.test(id) && BigInt(id) > lastLoanId) lastLoanId = BigInt(id);

  const accountQuery = db.query<{ role: string }, [string]>("SELECT role FROM app_user WHERE id = ?");
  const memberQuery = db.query<{ id: string }, [string]>("SELECT id FROM member WHERE user_id = ?");
  const catalogQuery = db.query<CatalogRow, []>(
    `SELECT b.id AS bookId, b.title, b.author, b.isbn, ${AVAILABLE} AS availableCopies FROM book b`);
  const bookQuery = db.query<{ title: string; available: number }, [string]>(
    `SELECT b.title, ${AVAILABLE} AS available FROM book b WHERE b.id = ?`);
  const activeBooksQuery = db.query<{ bookId: string; borrowedAt: string }, [string]>(
    "SELECT book_id AS bookId, borrowed_at AS borrowedAt FROM loan WHERE member_id = ? AND returned_at IS NULL");
  const activeLoansQuery = db.query<LoanRow & { isbn: string }, [string]>(
    `SELECT l.id AS loanId, b.title, b.author, b.isbn, l.borrowed_at AS borrowedAt
     FROM loan l JOIN book b ON b.id = l.book_id
     WHERE l.member_id = ? AND l.returned_at IS NULL ORDER BY l.seq`);
  const endLoan = db.query("UPDATE loan SET returned_at = ? WHERE id = ?");
  const allLoansQuery = db.query<Data["loans"][number], []>(
    `SELECT id, book_id AS bookId, member_id AS memberId, borrowed_at AS borrowedAt, returned_at AS returnedAt
     FROM loan ORDER BY seq`);

  /** NFR-003: the role of the signed-in account. */
  function requireAccount(accountId: string): string {
    const account = accountQuery.get(accountId);
    if (!account) throw new Error("Sign-in required");
    return account.role;
  }

  /** NFR-005: only a member; the id of the member record, or null when the account has none. */
  function requireMemberRole(accountId: string): string | null {
    if (requireAccount(accountId) !== "MEMBER") throw new Error("Access denied");
    return memberQuery.get(accountId)?.id ?? null;
  }

  function searchCatalog(accountId: string, term: string, _now: string): List<CatalogRow> {
    requireAccount(accountId);
    const books = catalogQuery.all();
    if (books.length === 0) return { rows: [], message: "The catalog contains no books yet." };
    const words = term.split(/\s+/).filter((word) => word !== "").map(foldCase);
    const matches = (b: CatalogRow) => {
      const fields = [b.title, b.author, b.isbn].map(foldCase);
      return words.every((word) => fields.some((field) => field.includes(word)));
    };
    const rows = books
      .filter(matches)
      .sort(byTitleAuthorIsbn);
    return { rows, message: rows.length === 0 ? "No books match your search." : null };
  }

  const borrow = db.transaction((accountId: string, bookId: string, now: string): Result => {
    const memberId = requireMemberRole(accountId);
    if (memberId === null) throw new Error("The account has no member record"); // OQ-017
    const book = bookQuery.get(bookId);
    if (!book) throw new Error("Book not found");
    requireDateTime(now);

    const refuse = (message: string): Result => ({ done: false, messages: [message] });
    if (book.available <= 0) return refuse(`All copies of ${book.title} are on loan.`);
    const atHome = activeBooksQuery.all(memberId);
    if (atHome.some((loan) => loan.bookId === bookId)) return refuse(`You already have ${book.title} at home.`);
    if (atHome.some((loan) => instant(now) - instant(loan.borrowedAt) > LOAN_PERIOD_MS)) {
      return refuse("Return your overdue books first.");
    }
    if (atHome.length >= LOAN_LIMIT) {
      return refuse("You have reached the limit of three books. Return one before you borrow another.");
    }

    insertLoan.run(String(++lastLoanId), bookId, memberId, now, null);
    return { done: true, messages: [`You borrowed ${book.title}.`] };
  });

  function returnList(accountId: string, _now: string): List<LoanRow> {
    const memberId = requireMemberRole(accountId);
    // UC-003 does not require a member record; without one there is no active loan (A1).
    const rows = memberId === null ? [] : activeLoansQuery.all(memberId)
      .sort((a, b) => instant(a.borrowedAt) - instant(b.borrowedAt) || byTitleAuthorIsbn(a, b))
      .map(({ isbn, ...row }): LoanRow => row);
    return { rows, message: rows.length === 0 ? "You have no books at home." : null };
  }

  const returnBook = db.transaction((accountId: string, loanId: string, now: string): Result => {
    const loan = returnList(accountId, now).rows.find((row) => row.loanId === loanId); // BR-002
    if (!loan) throw new Error("Loan not found");
    requireDateTime(now);
    if (instant(now) < instant(loan.borrowedAt)) throw new Error("The return must not be before the borrowing");
    endLoan.run(now, loanId);
    return { done: true, messages: [`You returned ${loan.title}.`] };
  });

  return {
    searchCatalog,
    borrow: (accountId: string, bookId: string, now: string): Result => borrow(accountId, bookId, now),
    returnList,
    returnBook: (accountId: string, loanId: string, now: string): Result => returnBook(accountId, loanId, now),
    loans: (): Data["loans"] => allLoansQuery.all(),
  };
}

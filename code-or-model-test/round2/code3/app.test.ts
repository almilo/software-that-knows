import { describe, expect, test } from "bun:test";
import { createApp, type Data } from "./app";

const NOW = "2026-10-20T09:30:00";
const OLD = "2026-10-10T12:00:00";
const book = (id: string, title: string, author = "Author", copies = 1, isbn = `978000000000${id}`) =>
  ({ id, title, author, isbn, copies });
const loan = (id: string, bookId: string, memberId = "m1", returnedAt: string | null = null, borrowedAt = OLD) =>
  ({ id, bookId, memberId, borrowedAt, returnedAt });

function app(books: Data["books"], loans: Data["loans"] = []) {
  return createApp({
    accounts: [
      { id: "a1", username: "alice", role: "MEMBER" },
      { id: "a2", username: "bob", role: "MEMBER" },
      { id: "a3", username: "norecord", role: "MEMBER" },
      { id: "lib", username: "librarian", role: "LIBRARIAN" },
    ],
    members: [
      { id: "m1", accountId: "a1", name: "Alice", email: "a@x.org" },
      { id: "m2", accountId: "a2", name: "Bob", email: "b@x.org" },
    ],
    books, loans,
  });
}
const seven = [1, 2, 3, 4, 5, 6, 7].map((n) => book(String(n), `T${n}`));

describe("UC-001 search catalog", () => {
  const ids = (a: ReturnType<typeof app>, term: string) => a.searchCatalog("a1", term, NOW).rows.map((r) => r.bookId);

  test("shows all columns, for member and librarian", () => {
    const a = app([book("1", "Emma", "Jane Austen", 3)], [loan("1", "1"), loan("2", "1", "m2", NOW)]);
    const expected = { rows: [{ bookId: "1", title: "Emma", author: "Jane Austen", isbn: "9780000000001", availableCopies: 2 }], message: null };
    expect(a.searchCatalog("a1", "", NOW)).toEqual(expected);
    expect(a.searchCatalog("lib", "", NOW)).toEqual(expected);
    expect(a.searchCatalog("a3", "", NOW)).toEqual(expected);
  });
  test("unknown account is rejected", () => expect(() => app([]).searchCatalog("x", "", NOW)).toThrow());
  test("empty catalog", () => {
    for (const term of ["", "x"]) {
      expect(app([]).searchCatalog("a1", term, NOW)).toEqual({ rows: [], message: "The catalog contains no books yet." });
    }
  });
  test("no match", () =>
    expect(app(seven).searchCatalog("a1", "zzz", NOW)).toEqual({ rows: [], message: "No books match your search." }));
  test("matches title, author and ISBN, ignoring case and outer spaces", () => {
    const a = app([book("1", "Émile", "Rousseau"), book("2", "100% Wool", "K_nit"), book("3", "ΟΔΟΣ", "Ö. Müller")]);
    expect(ids(a, "  éMI ")).toEqual(["1"]);
    expect(ids(a, "ROUSS")).toEqual(["1"]);
    expect(ids(a, "0003")).toEqual(["3"]);
    expect(ids(a, "MÜLL")).toEqual(["3"]);
    expect(ids(a, "οδοσ")).toEqual(["3"]);
    expect(ids(a, "%")).toEqual(["2"]);
    expect(ids(a, "_")).toEqual(["2"]);
  });
  test("term of spaces lists all", () => expect(ids(app(seven), "   ")).toHaveLength(7));
  test("every word must be in some field, in any order", () => {
    const a = app([book("1", "Clean Code", "Robert Martin"), book("2", "Clean Air", "Ann Lee"), book("3", "Refactoring", "Martin Fowler")]);
    expect(ids(a, "clean martin")).toEqual(["1"]);
    expect(ids(a, "  MARTIN   0001 lea ")).toEqual(["1"]);
    expect(ids(a, "clean")).toEqual(["2", "1"]);
    expect(ids(a, "clean fowler")).toEqual([]);
    expect(ids(a, "codeRobert")).toEqual([]);
  });
  test("sorts by title, author, ISBN, ignoring case", () => {
    const a = app([
      book("1", "zebra"), book("2", "Apple", "b"), book("3", "apple", "C"), book("4", "APPLE", "a"),
      book("6", "Émile"), book("7", "Fish"), book("5", "apple", "B", 1, "9780000000000"),
    ]);
    expect(ids(a, "")).toEqual(["4", "5", "2", "3", "6", "7", "1"]);
  });
  test("never shows fewer than 0 copies", () => {
    const a = app([book("1", "T")], [loan("1", "1"), loan("2", "1", "m2")]);
    expect(a.searchCatalog("a1", "", NOW).rows[0]!.availableCopies).toBe(0);
  });
});

describe("UC-002 borrow book", () => {
  test("records the loan", () => {
    const a = app([book("1", "Emma")], [loan("2", "1", "m2", NOW)]);
    expect(a.borrow("a1", "1", NOW)).toEqual({ done: true, messages: ["You borrowed Emma."] });
    const added = a.loans()[1]!;
    expect(added).toMatchObject({ bookId: "1", memberId: "m1", borrowedAt: NOW, returnedAt: null });
    expect(added.id).not.toBe("2");
    expect(a.searchCatalog("a1", "", NOW).rows[0]!.availableCopies).toBe(0);
  });
  const refused = (a: ReturnType<typeof app>, bookId: string, message: string) => {
    const before = a.loans();
    expect(a.borrow("a1", bookId, NOW)).toEqual({ done: false, messages: [message] });
    expect(a.loans()).toEqual(before);
  };
  test("no copy, checked before the member's own loan, overdue loans and the limit", () => {
    const five = ["1", "2", "3", "4", "5"].map((n) => loan(n, n, "m1", null, "2026-01-01T00:00:00"));
    refused(app(seven, five), "1", "All copies of T1 are on loan.");
    refused(app(seven, [...five, loan("6", "6", "m2")]), "6", "All copies of T6 are on loan.");
  });
  test("already borrowed, checked before overdue loans and the limit", () =>
    refused(app(seven.map((b) => ({ ...b, copies: 2 })), ["1", "2", "3"].map((n) => loan(n, n, "m1", null, "2026-01-01T00:00:00"))), "1",
      "You already have T1 at home."));
  test("limit of three; more loans from the old limit are kept and returned as usual", () => {
    const message = "You have reached the limit of three books. Return one before you borrow another.";
    refused(app(seven, ["1", "2", "3"].map((n) => loan(n, n))), "7", message);
    const a = app(seven, ["1", "2", "3", "4", "5"].map((n) => loan(n, n)));
    expect(a.returnList("a1", NOW).rows).toHaveLength(5);
    for (const n of ["1", "2", "3"]) {
      refused(a, "7", message);
      expect(a.returnBook("a1", n, NOW).done).toBe(true);
    }
    expect(a.borrow("a1", "7", NOW).done).toBe(true);
  });
  test("overdue after more than 21 days, checked before the limit", () => {
    const message = "Return your overdue books first.";
    const exact = "2026-09-29T09:30:00", late = "2026-09-29T09:29:59";
    expect(app(seven, [loan("1", "1", "m1", null, exact)]).borrow("a1", "2", NOW).done).toBe(true);
    refused(app(seven, ["1", "2", "3"].map((n) => loan(n, n, "m1", null, late))), "7", message);
    const a = app(seven, [loan("1", "1", "m1", null, late)]);
    refused(a, "2", message);
    expect(a.returnBook("a1", "1", NOW).done).toBe(true);
    expect(a.borrow("a1", "2", NOW).done).toBe(true);
  });
  test("overdue loans of others and returned old loans do not count", () => {
    const a = app(seven, [loan("1", "1", "m2", null, "2026-01-01T00:00:00"), loan("2", "2", "m1", OLD, "2026-01-01T00:00:00")]);
    expect(a.borrow("a1", "2", NOW).done).toBe(true);
  });
  test("third loan is allowed and returned loans do not count", () => {
    const a = app(seven, [...["1", "2"].map((n) => loan(n, n)), loan("5", "5", "m1", NOW)]);
    expect(a.borrow("a1", "5", NOW).done).toBe(true);
  });
  test("rejects librarian, unknown account, no member record, unknown book", () => {
    const a = app(seven);
    for (const id of ["lib", "x", "a3"]) expect(() => a.borrow(id, "1", NOW)).toThrow();
    expect(() => a.borrow("a1", "99", NOW)).toThrow();
    expect(a.loans()).toEqual([]);
  });
});

describe("UC-003 return book", () => {
  test("lists own active loans", () => {
    const a = app(seven, [loan("1", "1", "m1", null, NOW), loan("2", "2"), loan("3", "3", "m2"), loan("4", "4", "m1", NOW)]);
    expect(a.returnList("a1", NOW)).toEqual({ message: null, rows: [
      { loanId: "2", title: "T2", author: "Author", borrowedAt: OLD },
      { loanId: "1", title: "T1", author: "Author", borrowedAt: NOW },
    ] });
  });
  test("loans of the same moment are in catalog order", () => {
    const a = app([book("1", "zoo"), book("2", "Bee", "b"), book("3", "bee", "A"), book("4", "ant"), book("5", "BEE", "B", 1, "9780000000000")],
      [loan("1", "1"), loan("2", "2"), loan("3", "3"), loan("4", "4", "m1", null, NOW), loan("5", "5")]);
    expect(a.returnList("a1", NOW).rows.map((r) => r.loanId)).toEqual(["3", "5", "2", "1", "4"]);
    expect(Object.keys(a.returnList("a1", NOW).rows[0]!).sort()).toEqual(["author", "borrowedAt", "loanId", "title"]);
  });
  test("returns, keeps history, and the book can be borrowed again", () => {
    const a = app(seven, [loan("1", "1")]);
    expect(a.returnBook("a1", "1", NOW)).toEqual({ done: true, messages: ["You returned T1."] });
    expect(a.loans()).toEqual([loan("1", "1", "m1", NOW)]);
    expect(a.returnList("a1", NOW)).toEqual({ rows: [], message: "You have no books at home." });
    expect(() => a.returnBook("a1", "1", NOW)).toThrow();
    expect(a.borrow("a1", "1", NOW).done).toBe(true);
    expect(a.loans()).toHaveLength(2);
  });
  test("a member without a record has no books", () => {
    expect(app(seven).returnList("a3", NOW)).toEqual({ rows: [], message: "You have no books at home." });
    expect(() => app(seven, [loan("1", "1")]).returnBook("a3", "1", NOW)).toThrow();
  });
  test("rejects other people's loans, librarian, unknown account and loan", () => {
    const a = app(seven, [loan("1", "1")]);
    for (const id of ["a2", "lib", "x"]) expect(() => a.returnBook(id, "1", NOW)).toThrow();
    for (const id of ["lib", "x"]) expect(() => a.returnList(id, NOW)).toThrow();
    expect(() => a.returnBook("a1", "9", NOW)).toThrow();
    expect(a.loans()[0]!.returnedAt).toBeNull();
  });
  test("a return is never before the borrowing", () => {
    const a = app(seven, [loan("1", "1", "m1", null, NOW)]);
    expect(() => a.returnBook("a1", "1", OLD)).toThrow();
    expect(a.loans()[0]!.returnedAt).toBeNull();
    expect(a.returnBook("a1", "1", NOW).done).toBe(true);
  });
});

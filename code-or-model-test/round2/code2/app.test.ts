import { describe, expect, test } from "bun:test";
import { createApp, type Data } from "./app";

const NOW = "2026-10-20T09:30:00";
const book = (id: string, title: string, copies = 1, author = "Author", isbn = `978000000000${id}`) =>
  ({ id, title, author, isbn, copies });
const loan = (id: string, bookId: string, memberId = "m1", returnedAt: string | null = null,
  borrowedAt = "2026-10-10T12:00:00") => ({ id, bookId, memberId, borrowedAt, returnedAt });

function app(part: Partial<Data> = {}) {
  return createApp({
    accounts: [
      { id: "a1", username: "ann", role: "MEMBER" },
      { id: "a2", username: "bob", role: "MEMBER" },
      { id: "a3", username: "alice", role: "MEMBER" }, // no member record
      { id: "lib", username: "librarian", role: "LIBRARIAN" },
    ],
    members: [
      { id: "m1", accountId: "a1", name: "Ann", email: "ann@x.org" },
      { id: "m2", accountId: "a2", name: "Bob", email: "bob@x.org" },
      { id: "m9", accountId: "lib", name: "Lib", email: "lib@x.org" },
    ],
    books: [], loans: [], ...part,
  });
}
const many = (n: number) => Array.from({ length: n }, (_, i) => book(String(i), `Book ${i}`, 3));

describe("UC-001", () => {
  const books = [
    book("1", "dune", 2, "Frank Herbert", "9780441013593"),
    book("2", "Emma", 1, "Jane Austen", "9780141439587"),
    book("3", "100% Wool_Craft", 1, "Zoë Ångström", "9783161484100"),
    book("4", "Die Straße", 1, "X"),
  ];
  const find = (term: string, who = "a1") => app({ books }).searchCatalog(who, term, NOW).rows.map((r) => r.bookId);

  test("lists all books with their columns for every signed-in account", () => {
    for (const who of ["a1", "a3", "lib"]) expect(find("", who)).toEqual(["3", "4", "1", "2"]);
    expect(app({ books }).searchCatalog("a1", "dune", NOW)).toEqual({
      rows: [{ bookId: "1", title: "dune", author: "Frank Herbert", isbn: "9780441013593", availableCopies: 2 }],
      message: null,
    });
    expect(() => find("", "nobody")).toThrow();
  });
  test("matches part of title, author or ISBN, ignoring case and outer spaces", () => {
    expect(find("  UN ")).toEqual(["1"]);
    expect(find("jane a")).toEqual(["2"]);
    expect(find("44101")).toEqual(["1"]);
    expect(find("ZOË Å")).toEqual(["3"]);
    expect(find("STRASSE")).toEqual(["4"]);
  });
  test("each word must be in some field, in any order", () => {
    expect(find("herbert dune")).toEqual(["1"]);
    expect(find("  EMMA   aus 97801 ")).toEqual(["2"]);
    expect(find("e")).toEqual(["4", "1", "2"]);
    expect(find("dune austen")).toEqual([]);
    expect(find("duneFrank")).toEqual([]);
    expect(find("dune dune")).toEqual(["1"]);
  });
  test("takes special characters literally", () => {
    expect(find("%")).toEqual(["3"]);
    expect(find("_")).toEqual(["3"]);
    expect(find("978-3-16")).toEqual([]);
  });
  test("only spaces lists all", () => expect(find("   ")).toHaveLength(4));
  test("messages", () => {
    const empty = { rows: [], message: "The catalog contains no books yet." };
    expect(app().searchCatalog("a1", "", NOW)).toEqual(empty);
    expect(app().searchCatalog("a1", "x", NOW)).toEqual(empty);
    expect(app({ books }).searchCatalog("a1", "zzz", NOW)).toEqual({ rows: [], message: "No books match your search." });
  });
  test("sorts by title, author (both without case), then ISBN", () => {
    const a = app({ books: [
      book("1", "zoo"), book("2", "Same", 1, "beta", "3"), book("3", "same", 1, "Beta", "2"),
      book("4", "SAME", 1, "alpha", "9"), book("5", "Älter"), book("6", "Bee"),
    ] });
    expect(a.searchCatalog("a1", "", NOW).rows.map((r) => r.bookId)).toEqual(["5", "6", "4", "3", "2", "1"]);
  });
  test("available copies count active loans only and never go below 0", () => {
    const a = app({
      books: [book("1", "A", 3), book("2", "B", 1)],
      loans: [loan("l1", "1"), loan("l2", "1", "m2", "2026-10-11T00:00:00"), loan("l3", "2"), loan("l4", "2", "m2")],
    });
    expect(a.searchCatalog("a1", "", NOW).rows.map((r) => r.availableCopies)).toEqual([2, 0]);
  });
});

describe("UC-002", () => {
  test("records the loan and lowers the available copies", () => {
    const a = app({ books: [book("1", "Dune", 2)] });
    expect(a.borrow("a1", "1", NOW)).toEqual({ done: true, messages: ["You borrowed Dune."] });
    expect(a.loans()).toEqual([
      { id: expect.any(String), bookId: "1", memberId: "m1", borrowedAt: NOW, returnedAt: null },
    ]);
    expect(a.searchCatalog("a1", "", NOW).rows[0]!.availableCopies).toBe(1);
  });
  const refused = (a: ReturnType<typeof app>, id: string, message: string) => {
    const before = a.loans();
    expect(a.borrow("a1", id, NOW)).toEqual({ done: false, messages: [message] });
    expect(a.loans()).toEqual(before);
  };
  test("no copy comes first, also when the member has the copy", () => {
    refused(app({ books: [book("1", "Dune")], loans: [loan("l", "1")] }), "1", "All copies of Dune are on loan.");
    refused(app({ books: [book("1", "Dune")], loans: [loan("l", "1", "m2"), loan("k", "1", "m2")] }), "1",
      "All copies of Dune are on loan.");
  });
  test("same book comes before overdue and the limit", () => {
    const loans = [0, 1, 2, 3, 4].map((i) => loan(`l${i}`, String(i)));
    refused(app({ books: many(6), loans: loans.map((l) => ({ ...l, borrowedAt: "2026-01-01T00:00:00" })) }), "0", "You already have Book 0 at home.");
  });
  test("limit of three, also with more loans in old data", () => {
    const limit = "You have reached the limit of three books. Return one before you borrow another.";
    for (const n of [3, 4, 5, 6]) {
      const loans = Array.from({ length: n }, (_, i) => loan(`l${i}`, String(i)));
      refused(app({ books: many(8), loans }), "7", limit);
    }
    const loans = [0, 1, 2].map((i) => loan(`l${i}`, String(i), "m1", i ? null : "2026-10-12T00:00:00"));
    expect(app({ books: many(8), loans }).borrow("a1", "7", NOW).done).toBe(true);
  });
  test("a member above the limit returns as usual and borrows again below three", () => {
    const loans = [0, 1, 2, 3, 4].map((i) => loan(`l${i}`, String(i)));
    const a = app({ books: many(8), loans });
    expect(a.returnList("a1", NOW).rows).toHaveLength(5);
    for (const id of ["l0", "l1", "l2"]) {
      expect(a.borrow("a1", "7", NOW).done).toBe(false);
      expect(a.returnBook("a1", id, NOW).done).toBe(true);
    }
    expect(a.borrow("a1", "7", NOW).done).toBe(true);
  });
  test("overdue after more than 21 times 24 hours, before the limit; returning still works", () => {
    const overdue = "Return your overdue books first.";
    const loans = [0, 1, 2].map((i) => loan(`l${i}`, String(i), "m1", null, "2026-10-10T12:00:00"));
    const one = app({ books: many(8), loans: loans.slice(0, 1) });
    refused(app({ books: many(8), loans: [{ ...loans[0]!, borrowedAt: "2026-09-29T09:29:59" }] }), "7", overdue);
    expect(one.borrow("a1", "6", "2026-10-31T12:00:00").done).toBe(true);
    expect(one.borrow("a1", "7", "2026-10-31T12:00:01")).toEqual({ done: false, messages: [overdue] });
    expect(one.borrow("a2", "7", "2026-10-31T12:00:01").done).toBe(true);
    expect(one.returnBook("a1", "l0", "2026-10-31T12:00:01").done).toBe(true);
    expect(one.borrow("a1", "7", "2026-10-31T12:00:01").done).toBe(true);
    const full = app({ books: [...many(8), book("9", "Gone")], loans: [...loans, loan("x", "9", "m2")] });
    const late = "2026-12-01T00:00:00";
    expect(full.borrow("a1", "7", late).messages).toEqual([overdue]);
    expect(full.borrow("a1", "9", late).messages).toEqual(["All copies of Gone are on loan."]);
  });
  test("throws for a librarian, no member record, unknown account or book", () => {
    const a = app({ books: [book("1", "Dune")] });
    for (const who of ["lib", "a3", "nobody"]) expect(() => a.borrow(who, "1", NOW)).toThrow();
    expect(() => a.borrow("a1", "x", NOW)).toThrow();
    expect(a.loans()).toEqual([]);
  });
});

describe("UC-003", () => {
  const data = {
    books: [book("1", "Dune", 2), book("2", "Emma")],
    loans: [loan("l1", "1"), loan("l2", "2", "m1", null, "2026-10-09T08:00:00"), loan("l3", "1", "m2"),
      loan("l4", "2", "m1", "2026-10-02T00:00:00", "2026-10-01T00:00:00")],
  };
  test("lists own active loans, oldest first", () => {
    expect(app(data).returnList("a1", NOW)).toEqual({ message: null, rows: [
      { loanId: "l2", title: "Emma", author: "Author", borrowedAt: "2026-10-09T08:00:00" },
      { loanId: "l1", title: "Dune", author: "Author", borrowedAt: "2026-10-10T12:00:00" },
    ] });
  });
  test("loans of the same moment are in the order of the catalog", () => {
    const a = app({
      books: [book("1", "zoo"), book("2", "Same", 1, "beta", "3"), book("3", "same", 1, "Beta", "2"),
        book("4", "SAME", 1, "alpha", "9"), book("5", "Old")],
      loans: [...["1", "2", "3", "4"].map((id) => loan(`l${id}`, id)), loan("l5", "5", "m1", null, "2026-10-01T00:00:00")],
    });
    expect(a.returnList("a1", NOW).rows.map((r) => r.loanId)).toEqual(["l5", "l4", "l3", "l2", "l1"]);
  });
  test("no active loans", () => {
    for (const who of ["a1", "a3"])
      expect(app().returnList(who, NOW)).toEqual({ rows: [], message: "You have no books at home." });
  });
  test("returns, keeps the history, and the book can be borrowed again", () => {
    const a = app(data);
    expect(a.returnBook("a1", "l1", NOW)).toEqual({ done: true, messages: ["You returned Dune."] });
    expect(a.loans()).toEqual(data.loans.map((l) => (l.id === "l1" ? { ...l, returnedAt: NOW } : l)));
    expect(a.returnList("a1", NOW).rows.map((r) => r.loanId)).toEqual(["l2"]);
    expect(a.searchCatalog("a1", "dune", NOW).rows[0]!.availableCopies).toBe(1);
    expect(a.borrow("a1", "1", NOW).done).toBe(true);
    expect(a.loans()).toHaveLength(5);
  });
  test("throws for loans of others, returned or unknown loans, and other accounts", () => {
    const a = app(data);
    for (const [who, id] of [["a1", "l3"], ["a1", "l4"], ["a1", "x"], ["a3", "l1"], ["lib", "l1"], ["nobody", "l1"]])
      expect(() => a.returnBook(who!, id!, NOW)).toThrow();
    expect(() => a.returnList("lib", NOW)).toThrow();
    expect(() => a.returnList("nobody", NOW)).toThrow();
    expect(a.loans()).toEqual(data.loans);
  });
  test("a return is never before the borrowing", () => {
    const a = app(data);
    expect(() => a.returnBook("a1", "l1", "2026-10-10T11:59:59")).toThrow();
    expect(a.loans()).toEqual(data.loans);
    expect(a.returnBook("a1", "l1", "2026-10-10T12:00:00").done).toBe(true);
  });
});

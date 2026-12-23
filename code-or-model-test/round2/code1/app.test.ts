import { describe, expect, test } from "bun:test";
import { createApp, type Data } from "./app";

const T0 = "2026-10-10T12:00:00", NOW = "2026-10-20T09:30:00";
const book = (id: string, title: string, copies = 2, author = "Author " + id, isbn = "97800000000" + id.padStart(2, "0")) =>
  ({ id, title, author, isbn, copies });
const loan = (id: string, bookId: string, memberId: string, returnedAt: string | null = null, borrowedAt = T0) =>
  ({ id, bookId, memberId, borrowedAt, returnedAt });
const data = (over: Partial<Data> = {}): Data => ({
  accounts: [
    { id: "1", username: "librarian", role: "LIBRARIAN" }, { id: "2", username: "alice", role: "MEMBER" },
    { id: "3", username: "bob", role: "MEMBER" }, { id: "4", username: "norecord", role: "MEMBER" },
  ],
  members: [{ id: "20", accountId: "2", name: "Alice", email: "a@x.org" }, { id: "30", accountId: "3", name: "Bob", email: "b@x.org" }],
  books: [1, 2, 3, 4, 5, 6, 7].map((n) => book(String(n), "Book " + n)),
  loans: [], ...over,
});
const titles = (d: Data, term: string) => createApp(d).searchCatalog("2", term, NOW).rows.map((r) => r.title);

describe("UC-001", () => {
  test("lists all books for members and librarians", () => {
    const app = createApp(data({ books: [book("1", "B"), book("2", "A", 3)], loans: [loan("1", "2", "20"), loan("2", "2", "30", NOW)] }));
    const expected = { rows: [
      { bookId: "2", title: "A", author: "Author 2", isbn: "9780000000002", availableCopies: 2 },
      { bookId: "1", title: "B", author: "Author 1", isbn: "9780000000001", availableCopies: 2 }], message: null };
    expect(app.searchCatalog("1", "", NOW)).toEqual(expected);
    expect(app.searchCatalog("4", "   ", NOW)).toEqual(expected);
  });
  test("matches title, author and ISBN anywhere, ignoring case and outer spaces", () => {
    const d = data({ books: [book("1", "Der Übergang", 1, "Ann Lee"), book("2", "100% C_x", 1, "Émile Zola")] });
    expect(titles(d, " üBERg ")).toEqual(["Der Übergang"]);
    expect(titles(d, "éMILE")).toEqual(["100% C_x"]);
    expect(titles(d, "n l")).toEqual(["Der Übergang"]);
    expect(titles(d, "0002")).toEqual(["100% C_x"]);
    expect(titles(d, "%")).toEqual(["100% C_x"]);
    expect(titles(d, "_")).toEqual(["100% C_x"]);
    expect(titles(d, "978-0")).toEqual([]);
  });
  test("each word must match, in any field", () => {
    const d = data({ books: [book("1", "Clean Code", 1, "Robert Martin"), book("2", "Clean Air", 1, "Zoe Li")] });
    expect(titles(d, "clean martin")).toEqual(["Clean Code"]);
    expect(titles(d, "  CODE   clean 0001 ")).toEqual(["Clean Code"]);
    expect(titles(d, "clean")).toEqual(["Clean Air", "Clean Code"]);
    expect(titles(d, "clean smith")).toEqual([]);
    expect(titles(d, "codemartin")).toEqual([]);
  });
  test("sorts by title, author, ISBN ignoring case, with accents in the alphabet", () => {
    const d = data({ books: [book("1", "zebra", 1), book("2", "Éclair", 1), book("3", "apple", 1, "bob"),
      book("4", "APPLE", 1, "Carl"), book("5", "Apple", 1, "BOB", "9770"), book("6", "Fig", 1)] });
    expect(createApp(d).searchCatalog("2", "", NOW).rows.map((r) => r.bookId)).toEqual(["5", "3", "4", "2", "6", "1"]);
  });
  test("shows 0, never less, without available copies", () => {
    const d = data({ books: [book("1", "A", 1)], loans: [loan("1", "1", "20"), loan("2", "1", "30")] });
    expect(createApp(d).searchCatalog("2", "", NOW).rows[0]!.availableCopies).toBe(0);
  });
  test("messages", () => {
    expect(createApp(data({ books: [] })).searchCatalog("2", "", NOW)).toEqual({ rows: [], message: "The catalog contains no books yet." });
    expect(createApp(data()).searchCatalog("2", "xyz", NOW)).toEqual({ rows: [], message: "No books match your search." });
  });
  test("requires sign-in", () => expect(() => createApp(data()).searchCatalog("99", "", NOW)).toThrow());
  test("answers within 1 second with 10,000 books (NFR-001)", () => {
    const app = createApp(data({ books: Array.from({ length: 10000 }, (_, i) => book(String(i), "T" + i)),
      loans: Array.from({ length: 10000 }, (_, i) => loan(String(i), String(i), "20")) }));
    const start = performance.now();
    expect(app.searchCatalog("2", "t", NOW).rows.length).toBe(10000);
    expect(performance.now() - start).toBeLessThan(1000);
  });
});

describe("UC-002", () => {
  test("records the loan and lowers the available copies", () => {
    const app = createApp(data({ loans: [loan("7", "2", "30")] }));
    expect(app.borrow("2", "1", NOW)).toEqual({ done: true, messages: ["You borrowed Book 1."] });
    expect(app.loans()).toEqual([loan("7", "2", "30"), loan("8", "1", "20", null, NOW)]);
    expect(app.searchCatalog("2", "Book 1", NOW).rows[0]!.availableCopies).toBe(1);
  });
  test("refusals, in the order of the steps", () => {
    const three = ["1", "2", "3"].map((b) => loan("1" + b, b, "20"));
    const books = [book("1", "Book 1", 1), ...data().books.slice(1, 6), book("7", "Book 7", 1)];
    const app = createApp(data({ books, loans: [...three, loan("9", "7", "30")] }));
    const refused = (m: string) => ({ done: false, messages: [m] });
    expect(app.borrow("2", "1", NOW)).toEqual(refused("All copies of Book 1 are on loan."));
    expect(app.borrow("2", "7", NOW)).toEqual(refused("All copies of Book 7 are on loan."));
    expect(app.borrow("2", "2", NOW)).toEqual(refused("You already have Book 2 at home."));
    expect(app.borrow("2", "6", NOW)).toEqual(refused("You have reached the limit of three books. Return one before you borrow another."));
    expect(app.loans().length).toBe(4);
  });
  test("the third loan is allowed; older data above the limit is refused", () => {
    const loans = ["1", "2"].map((b) => loan(b, b, "20"));
    expect(createApp(data({ loans })).borrow("2", "5", NOW).done).toBe(true);
    const app = createApp(data({ loans: ["1", "2", "3", "4", "5"].map((b) => loan(b, b, "20")) }));
    const limit = { done: false, messages: ["You have reached the limit of three books. Return one before you borrow another."] };
    for (const id of ["1", "2", "3"]) {
      expect(app.borrow("2", "7", NOW)).toEqual(limit);
      expect(app.returnBook("2", id, NOW).done).toBe(true);
    }
    expect(app.borrow("2", "7", NOW).done).toBe(true);
  });
  test("overdue only after more than 21 times 24 hours", () => {
    const app = createApp(data({ loans: [loan("1", "1", "20"), loan("2", "2", "30")] }));
    expect(app.borrow("2", "3", "2026-10-31T12:00:01")).toEqual({ done: false, messages: ["Return your overdue books first."] });
    expect(app.borrow("2", "3", "2026-10-31T12:00:00").done).toBe(true);
  });
  test("overdue comes after the same book and before the limit; returning ends it", () => {
    const late = "2026-12-01T00:00:00";
    const app = createApp(data({ loans: ["1", "2", "3"].map((b) => loan(b, b, "20", null, b === "2" ? T0 : late)) }));
    expect(app.borrow("2", "2", late).messages).toEqual(["You already have Book 2 at home."]);
    expect(app.borrow("2", "4", late).messages).toEqual(["Return your overdue books first."]);
    expect(app.returnBook("2", "2", late).done).toBe(true);
    expect(app.borrow("2", "4", late).done).toBe(true);
  });
  test("returned loans do not count", () => {
    const loans = ["1", "1", "2", "3", "4", "5"].map((b, i) => loan("L" + i, b, "20", NOW));
    expect(createApp(data({ loans })).borrow("2", "1", NOW).done).toBe(true);
  });
  test("throws for librarian, unknown account, no member record, unknown book", () => {
    const app = createApp(data({ members: [...data().members, { id: "10", accountId: "1", name: "L", email: "l@x.org" }] }));
    for (const [a, b] of [["1", "1"], ["99", "1"], ["4", "1"], ["2", "99"]] as const) expect(() => app.borrow(a, b, NOW)).toThrow();
    expect(app.loans()).toEqual([]);
  });
});

describe("UC-003", () => {
  test("lists only the own active loans, oldest first", () => {
    const app = createApp(data({ loans: [loan("1", "1", "20", null, NOW), loan("2", "2", "20"), loan("3", "3", "20", NOW), loan("4", "4", "30")] }));
    expect(app.returnList("2", NOW)).toEqual({ rows: [
      { loanId: "2", title: "Book 2", author: "Author 2", borrowedAt: T0 },
      { loanId: "1", title: "Book 1", author: "Author 1", borrowedAt: NOW }], message: null });
  });
  test("loans of the same moment are in the order of the catalog", () => {
    const books = [book("1", "b"), book("2", "A", 1, "Z"), book("3", "a", 1, "y"), book("4", "C")];
    const app = createApp(data({ books, loans: [loan("1", "1", "20"), loan("2", "2", "20"), loan("3", "3", "20"), loan("4", "4", "20", null, "2026-10-09T12:00:00")] }));
    expect(app.returnList("2", NOW).rows.map((r) => r.loanId)).toEqual(["4", "3", "2", "1"]);
  });
  test("ends the loan, keeps it as history, and the book can be borrowed again", () => {
    const app = createApp(data({ loans: [loan("1", "1", "20")] }));
    expect(app.returnBook("2", "1", NOW)).toEqual({ done: true, messages: ["You returned Book 1."] });
    expect(app.loans()).toEqual([loan("1", "1", "20", NOW)]);
    expect(app.searchCatalog("2", "Book 1", NOW).rows[0]!.availableCopies).toBe(2);
    expect(app.returnList("2", NOW)).toEqual({ rows: [], message: "You have no books at home." });
    expect(app.borrow("2", "1", NOW).done).toBe(true);
  });
  test("a duplicate active loan of older data is returned one at a time", () => {
    const app = createApp(data({ loans: [loan("1", "1", "20"), loan("2", "1", "20")] }));
    app.returnBook("2", "2", NOW);
    expect(app.returnList("2", NOW).rows.map((r) => r.loanId)).toEqual(["1"]);
  });
  test("throws for foreign, returned and unknown loans, and for librarians", () => {
    const loans = [loan("1", "1", "30"), loan("2", "2", "20", NOW)];
    const app = createApp(data({ loans }));
    for (const [a, l] of [["2", "1"], ["2", "2"], ["2", "9"], ["1", "1"], ["99", "1"], ["4", "1"]] as const)
      expect(() => app.returnBook(a, l, NOW)).toThrow();
    expect(() => app.returnList("1", NOW)).toThrow();
    expect(() => app.returnList("99", NOW)).toThrow();
    expect(app.loans()).toEqual(loans);
  });
  test("a member without a member record has no books at home", () =>
    expect(createApp(data()).returnList("4", NOW)).toEqual({ rows: [], message: "You have no books at home." }));
  test("a return before the borrowing is an error; at the same time it is fine", () => {
    const app = createApp(data({ loans: [loan("1", "1", "20")] }));
    expect(() => app.returnBook("2", "1", "2026-10-10T11:59:59")).toThrow();
    expect(app.loans()[0]!.returnedAt).toBeNull();
    expect(app.returnBook("2", "1", T0).done).toBe(true);
  });
});

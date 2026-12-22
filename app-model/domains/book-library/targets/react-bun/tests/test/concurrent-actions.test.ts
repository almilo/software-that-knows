// The rules that read other rows, when actions run at the same time: the same two races as in the test of the first
// stack (ConcurrentActionsTest). In each race exactly one action may succeed.
// Test data: alice without a loan, carla with one, bob with five.
import { beforeEach, describe, expect, test } from "bun:test";
import type { ActionResult } from "../src/api";
import { resetToTestData } from "../src/server/database";
import { send, signIn, sql } from "./server";

const ROUNDS = 20;
const FIRST_BOOK = 9900;

beforeEach(() => resetToTestData(sql));

describe("two actions at the same time", () => {
  test("two members cannot both borrow the last copy", async () => {
    const [alice, carla] = await Promise.all([signIn("alice", "alice"), signIn("carla", "carla")]);
    await inRounds(async (round) => {
      const book = await addBook(round);
      expect(await outcomes(borrow(alice, book), borrow(carla, book))).toEqual(["DONE", "REFUSED"]);
      expect(await activeLoans()).toBe(before + 1);
      await sql`DELETE FROM loan WHERE book_id = ${book}`;
    });
  });

  test("a member with four loans cannot borrow two books at once", async () => {
    await sql`UPDATE loan SET returned_at = borrowed_at + interval '1 day' WHERE id = 915`;
    const bob = await signIn("bob", "bob");
    await inRounds(async (round) => {
      const [first, second] = [await addBook(2 * round), await addBook(2 * round + 1)];
      expect(await outcomes(borrow(bob, first), borrow(bob, second))).toEqual(["DONE", "REFUSED"]);
      expect(await activeLoans()).toBe(before);
      await sql`DELETE FROM loan WHERE book_id IN (${first}, ${second})`;
    });
  });
});

const before = 11; // The active loans of the test data.

function inRounds(run: (round: number) => Promise<void>) {
  return Array.from({ length: ROUNDS }, (_, round) => round).reduce(
    (previous, round) => previous.then(() => run(round)),
    Promise.resolve(),
  );
}

async function borrow(cookie: string, book: number) {
  return (await (await send(cookie, "/api/actions/BorrowBook", { target: String(book) })).json()) as ActionResult;
}

async function outcomes(...actions: Promise<ActionResult>[]) {
  return (await Promise.all(actions)).map(({ outcome }) => outcome).sort();
}

async function activeLoans() {
  const [{ count }] = (await sql`SELECT count(*)::int AS count FROM loan WHERE returned_at IS NULL`) as [
    { count: number },
  ];
  return count;
}

async function addBook(index: number) {
  const id = FIRST_BOOK + index;
  await sql`INSERT INTO book ${sql({ id, title: "Race", author: `Race ${index}`, isbn: isbn(978_000_000_000 + index), copies: 1 })}`;
  return id;
}

// An ISBN-13 with its check digit.
function isbn(twelveDigits: number) {
  const sum = String(twelveDigits)
    .split("")
    .reduce((total, digit, i) => total + Number(digit) * (i % 2 === 0 ? 1 : 3), 0);
  return `${twelveDigits}${(10 - (sum % 10)) % 10}`;
}

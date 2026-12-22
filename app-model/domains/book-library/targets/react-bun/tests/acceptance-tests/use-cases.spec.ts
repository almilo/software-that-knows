// The browser tests of the original application (UC001SearchCatalogIT, UC002BorrowBookIT, UC003ReturnBookIT,
// TC001BookReturnedIT and TC002NoLoanIT, at commit 007e256), step by step with the same names, test data and expected
// values. The originals find the parts of their own user interface, so only the way to find a part is different here.
import { expect, type Page } from "@playwright/test";
import { signIn, test } from "./application";

const { describe } = test;

// The books of UC-001 in the sequence of BR-004. The database also has the books of the other use cases, so these are
// a part of the catalog, in this sequence.
const CATALOG_ISBNS = [
  "9780132350884",
  "9780321125217",
  "9780321278654",
  "9780134757599",
  "9780201485677",
  "9780201616224",
  "9780135957059",
  "9780131177055",
];

describe("UC-001: Search Catalog", () => {
  test.beforeEach(async ({ page }) => {
    await signIn(page, "alice");
    await page.goto("/catalog");
  });

  test("NFR-003: A request without a signed-in user is redirected to the sign-in screen", async ({ page }) => {
    await page.context().clearCookies();
    await page.goto("/catalog");
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByLabel("Username")).toBeVisible();
  });

  test("Step 2: The catalog shows the columns Title, Author, ISBN, and Available Copies", async ({ page }) => {
    await expect(page.getByRole("columnheader")).toHaveText(["Title", "Author", "ISBN", "Available Copies"]);
    await expect(rows(page).first().getByRole("cell")).toContainText([
      "Clean Code",
      "Robert C. Martin",
      "9780132350884",
      "2",
    ]);
  });

  test("Step 2: All books are sorted by title, then author, then ISBN", async ({ page }) => {
    expect(await isbnsOfTheUseCase(page)).toEqual(CATALOG_ISBNS);
  });

  test("Step 4: A search term shows the matching books", async ({ page }) => {
    await page.getByLabel("Search").fill("fowler");
    await expect(rows(page)).toHaveCount(2);
    await expect(rows(page)).toContainText(["9780134757599", "9780201485677"]);
  });

  test("A2: A search term without a match shows the message instead of the list", async ({ page }) => {
    await page.getByLabel("Search").fill("Harry Potter");
    await expect(page.getByText("No books match your search.")).toBeVisible();
    await expect(rows(page)).toHaveCount(0);
  });

  test("A3: Clearing the search term lists all books again", async ({ page }) => {
    await page.getByLabel("Search").fill("fowler");
    await expect(rows(page).first()).toContainText("9780134757599");
    await page.getByLabel("Search").clear();
    await expect(rows(page).first()).toContainText("9780132350884");
    expect(await isbnsOfTheUseCase(page)).toEqual(CATALOG_ISBNS);
  });
});

describe("UC-002: Borrow Book", () => {
  test("Step 6: The message and the new available copies are shown", async ({ page }) => {
    await borrow(page, "alice", "9780135957059");
    await expectMessage(page, "status", "You borrowed The Pragmatic Programmer.");
    await expect(availableCopies(page, "9780135957059")).toHaveText("1");
  });

  test("A1: Borrowing a book without an available copy shows the message", async ({ page }) => {
    await borrow(page, "alice", "9780321125217");
    await expectMessage(page, "alert", "All copies of Domain-Driven Design are on loan.");
  });

  test("A2: Borrowing a book the member already has shows the message", async ({ page }) => {
    await borrow(page, "carla", "9780201835953");
    await expectMessage(page, "alert", "You already have The Mythical Man-Month at home.");
  });

  test("A3: A member with five active loans cannot borrow a sixth book", async ({ page }) => {
    await borrow(page, "bob", "9780135957059");
    await expectMessage(page, "alert", "You have five books at home. Return one before you borrow another.");
  });
});

describe("UC-003: Return Book", () => {
  test("Step 5: The message and the active loans without the returned book are shown", async ({ page }) => {
    await signIn(page, "dora");
    await page.goto("/return-book");
    await expect(rows(page)).toContainText(["Specification by Example", "User Story Mapping"]);
    await expect(rows(page)).toHaveCount(2);
    await row(page, "User Story Mapping").getByRole("button", { name: "Return" }).click();
    await expectMessage(page, "status", "You returned User Story Mapping.");
    await expect(rows(page)).toHaveCount(1);
    await expect(rows(page)).toContainText(["Specification by Example"]);
  });

  test("A1: A member without an active loan sees the message", async ({ page }) => {
    await signIn(page, "alice");
    await page.goto("/return-book");
    await expect(page.getByText("You have no books at home.")).toBeVisible();
    await expect(rows(page)).toHaveCount(0);
  });
});

test("TC-001: Book Returned", async ({ page }) => {
  await signIn(page, "alice");
  await search(page, "Pragmatic");
  await expect(availableCopies(page, "David Thomas")).toHaveText("2");
  await row(page, "David Thomas").getByRole("button", { name: "Borrow" }).click();
  await expectMessage(page, "status", "You borrowed The Pragmatic Programmer.");
  await expect(availableCopies(page, "David Thomas")).toHaveText("1");
  await page.goto("/return-book");
  await row(page, "The Pragmatic Programmer").getByRole("button", { name: "Return" }).click();
  await expectMessage(page, "status", "You returned The Pragmatic Programmer.");
  await search(page, "Pragmatic");
  await expect(availableCopies(page, "David Thomas")).toHaveText("2");
  await page.goto("/return-book");
  await expect(page.getByText("You have no books at home.")).toBeVisible();
});

test("TC-002: No Loan", async ({ page }) => {
  await signIn(page, "alice");
  await search(page, "Domain-Driven");
  await row(page, "Eric Evans").getByRole("button", { name: "Borrow" }).click();
  await expectMessage(page, "alert", "All copies of Domain-Driven Design are on loan.");
  await search(page, "Domain-Driven");
  await expect(availableCopies(page, "Eric Evans")).toHaveText("0");
});

// The person sees the message without a scroll.
async function expectMessage(page: Page, role: "alert" | "status", text: string) {
  await expect(page.getByRole(role)).toContainText(text);
  await expect(page.getByRole(role)).toBeInViewport();
}

async function borrow(page: Page, name: string, isbn: string) {
  await signIn(page, name);
  await page.goto("/catalog");
  await row(page, isbn).getByRole("button", { name: "Borrow" }).click();
}

async function search(page: Page, term: string) {
  await page.goto("/catalog");
  await page.getByLabel("Search").fill(term);
  await expect(rows(page).first()).toContainText(term);
}

function rows(page: Page) {
  return page.getByRole("row").filter({ has: page.getByRole("button") });
}

function row(page: Page, text: string) {
  return rows(page).filter({ hasText: text });
}

function availableCopies(page: Page, text: string) {
  return row(page, text).getByRole("cell").nth(3);
}

async function isbnsOfTheUseCase(page: Page) {
  await expect(rows(page).first()).toBeVisible();
  const texts = await rows(page).allInnerTexts();
  return texts.map((text) => /\d{13}/.exec(text)![0]).filter((isbn) => CATALOG_ISBNS.includes(isbn));
}

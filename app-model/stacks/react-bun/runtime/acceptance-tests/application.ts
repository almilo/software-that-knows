// A test of the running application in a browser. Each test starts with the test data as it is in the model's project.
import { execFileSync } from "node:child_process";
import { expect, type Page, test as base } from "@playwright/test";

export const test = base.extend<{ testData: void }>({
  testData: [
    // oxlint-disable-next-line no-empty-pattern -- Playwright reads the names of the fixtures from the pattern.
    async ({}, use) => {
      execFileSync("bun", ["src/server/reset.ts"]);
      await use();
    },
    { auto: true },
  ],
});

// The password of a test account is its name. A sign-in leads away from the sign-in page.
export async function signIn(page: Page, name: string) {
  await page.goto("/login");
  await page.getByLabel("Username").fill(name);
  await page.getByLabel("Password").fill(name);
  await page.getByRole("button", { name: "Log in" }).click();
  await expect(page).not.toHaveURL(/login/);
}

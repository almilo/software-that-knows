import { defineConfig } from "@playwright/test";

const PORT = process.env.PORT ?? "8099";

export default defineConfig({
  testDir: "acceptance-tests",
  workers: 1, // The tests share one database.
  reporter: "list",
  // The installed Chrome: the tests of another project can remove the browsers that Playwright downloads.
  use: { channel: "chrome", baseURL: `http://localhost:${PORT}` },
  webServer: { command: "bun run start", url: `http://localhost:${PORT}`, env: { PORT } },
});

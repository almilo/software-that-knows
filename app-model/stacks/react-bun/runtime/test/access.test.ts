// What a request without the right to it gets.
import { beforeAll, describe, expect, test } from "bun:test";
import { application } from "../src/generated/application";
import { testData } from "../src/generated/test-data";
import type { Session } from "../src/api";
import { resetToTestData } from "../src/server/database";
import { send, sql } from "./server";

beforeAll(() => resetToTestData(sql));

describe("a request without a session", () => {
  test("gets no row and no action", async () => {
    const paths = [
      ...application.views.map(({ name }) => ({ path: `/api/views/${name}` })),
      ...application.actions.map(({ name }) => ({ path: `/api/actions/${name}`, body: { target: "1" } })),
    ];
    const answers = await Promise.all(
      paths.map(({ path, body }: { path: string; body?: { target: string } }) => send("", path, body)),
    );
    expect(answers.map(({ status }) => status)).toEqual(paths.map(() => 401));
  });

  test("sees only the title of the application", async () => {
    const session = (await (await send("", "/api/session")).json()) as Session;
    expect(session).toEqual({ title: application.title, account: null });
  });
});

describe("the sign-in", () => {
  test("refuses a wrong password and an unknown name in the same way", async () => {
    const { table, passwordColumn } = application.signIn;
    const { values } = testData.find((row) => row.table === table)!;
    const known = Object.entries(values).filter(([column]) => column !== passwordColumn && column !== "id");
    const answers = await Promise.all(
      [...known.map(([, value]) => String(value)), "nobody at all"].map((name) =>
        send("", "/api/session", { name, password: "wrong" }),
      ),
    );
    expect(new Set(answers.map(({ status }) => status))).toEqual(new Set([401]));
  });

  test("stores no password in plain text", async () => {
    const { table, passwordColumn } = application.signIn;
    const stored = (await sql`SELECT ${sql(passwordColumn)} AS password FROM ${sql(table)}`) as { password: string }[];
    expect(stored.every(({ password }) => password.startsWith("$argon2id$"))).toBeTrue();
  });
});

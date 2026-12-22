// The scenarios of the knowledge model, on the running server. The expected results are the results of the reference
// engine for the same steps on the same test data: the stack must decide as the model does. The rows of a view are
// compared without their id; "{now}" is a time that the stack wrote during the test. A refused action shows one of the
// messages of the engine.
import { beforeEach, describe, expect, test } from "bun:test";
import { application } from "../src/generated/application";
import { scenarios } from "../src/generated/scenarios";
import type { ActionResult, Row, Rows } from "../src/api";
import { insert, resetToTestData } from "../src/server/database";
import type { Act, Open, Step } from "./scenarios";
import { send, signIn, sql } from "./server";

beforeEach(() => resetToTestData(sql));

describe("the scenarios of the knowledge model", () => {
  test.each(scenarios.generated.map((scenario) => [scenario.name, scenario] as const))("%s", async (_, scenario) => {
    await insert(sql, scenario.given);
    await inSequence(scenario.steps, check);
  });
  test.skip.each(scenarios.notGenerated)("%s: a view or an action is not in the use cases", () => {});
});

async function check({ signIn: { name, password }, act, open }: Step) {
  const cookie = await signIn(name, password);
  if (act) await checkAct(cookie, act);
  if (open) await checkOpen(cookie, open);
}

async function checkAct(cookie: string, act: Act) {
  const response = await send(cookie, `/api/actions/${act.action}`, { target: String(act.target) });
  const { outcome, message } = (await response.json()) as ActionResult;
  expect(outcome).toBe(act.outcome);
  if (act.messages.length > 0) expect(act.messages).toContain(message);
}

async function checkOpen(cookie: string, open: Open) {
  const started = Date.now();
  const search = new URLSearchParams({ search: open.search ?? "" });
  const { rows, message } = (await (await send(cookie, `/api/views/${open.view}?${search}`)).json()) as Rows;
  expect(rows.map((row) => texts(open.view, row, started))).toEqual(open.rows);
  expect(message).toBe(open.message);
}

function texts(view: string, row: Row, started: number) {
  const { columns } = application.views.find(({ name }) => name === view)!;
  return columns.map(({ field, type }) => {
    const text = String(row[field] ?? "");
    return type === "dateTime" && started - new Date(text).getTime() < 60_000 ? "{now}" : text;
  });
}

async function inSequence<Item>(items: Item[], run: (item: Item) => Promise<void>) {
  await items.reduce((before, item) => before.then(() => run(item)), Promise.resolve());
}

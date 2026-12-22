// An action on a row: the role, the row, the preconditions, the effect, the rules, the confirmation. All of it or
// nothing.
import type { SQL } from "bun";
import type { ActionResult } from "../api";
import type { Action, Invariant, Query } from "../application";
import { type Database, run, serializable } from "./database";
import type { Account } from "./sessions";

class Refused extends Error {}

export async function act(
  sql: SQL,
  invariants: Invariant[],
  action: Action,
  account: Account,
  target: string,
): Promise<ActionResult> {
  if (!action.roles.includes(account.role)) return { outcome: "DENIED", message: "This action is not for your role." };
  const values = { account: account.id, role: account.role, target, now: localTime(new Date()) };
  try {
    return await serializable(sql, async (transaction) => {
      if (!(await holds(transaction, action.found)))
        return { outcome: "NOT_FOUND", message: "This entry is not available any more." } as const;
      const met = await Promise.all(action.preconditions.map((precondition) => holds(transaction, precondition)));
      if (met.includes(false))
        return { outcome: "PRECONDITION_FAILED", message: "This action is not possible for your account." } as const;
      await action.effect.reduce<Promise<unknown>>(
        (before, statement) => before.then(() => run(transaction, statement, values)),
        Promise.resolve(),
      );
      await checkRules(transaction, invariants);
      return { outcome: "DONE", message: await confirmation(transaction, action) } as const;
    });
  } catch (error) {
    if (error instanceof Refused) return { outcome: "REFUSED", message: error.message };
    throw error;
  }

  async function holds(transaction: Database, question: Query) {
    const [answer] = await run<{ exists: boolean }>(transaction, question, values);
    return answer!.exists;
  }

  async function confirmation(transaction: Database, { confirmation: told }: Action) {
    if (!told) return "";
    const [found] = told.values ? await run<Record<string, unknown>>(transaction, told.values, values) : [];
    return filled(told.text, found);
  }
}

// A violation throws, so that the transaction changes nothing.
async function checkRules(transaction: Database, invariants: Invariant[]) {
  const found = await Promise.all(
    invariants.map(async ({ message, violations }) => {
      const [violation] = await run<Record<string, unknown>>(transaction, violations, {});
      return violation && filled(message, violation);
    }),
  );
  const message = found.find((text) => text !== undefined);
  if (message !== undefined) throw new Refused(message);
}

// A text with {?name} for the values of a query.
function filled(text: string, values: Record<string, unknown> = {}) {
  return text.replaceAll(/\{\?(\w+)\}/g, (_, name: string) => String(values[name]));
}

// The date and time of this computer without a time zone, as the database stores it.
function localTime(date: Date) {
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().replace("Z", "");
}

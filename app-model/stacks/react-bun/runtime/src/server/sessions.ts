// The people who are signed in. A session is in the memory of the server: it ends after eight hours, or when the server
// stops.
import type { SQL } from "bun";
import type { Application } from "../application";
import { run } from "./database";

export type Account = { id: string; name: string; role: string };

const HOURS = 8;
const COOKIE = "session";
const sessions = new Map<string, { account: Account; expires: number }>();

export async function signIn(sql: SQL, { signIn: { query } }: Application, name: string, password: string) {
  const [found] = await run<Account & { password: string }>(sql, query, { name });
  const isCorrect = await Bun.password.verify(password, found?.password ?? (await unknownAccount));
  return found && isCorrect ? { id: String(found.id), name: found.name, role: found.role } : null;
}

export function open(request: Bun.BunRequest, account: Account) {
  const id = crypto.randomUUID();
  sessions.set(id, { account, expires: Date.now() + HOURS * 3_600_000 });
  request.cookies.set(COOKIE, id, {
    httpOnly: true,
    sameSite: "strict",
    secure: new URL(request.url).protocol === "https:",
    maxAge: HOURS * 3600,
  });
}

export function accountOf(request: Bun.BunRequest) {
  const session = sessions.get(request.cookies.get(COOKIE) ?? "");
  return session && session.expires > Date.now() ? session.account : null;
}

export function close(request: Bun.BunRequest) {
  sessions.delete(request.cookies.get(COOKIE) ?? "");
  request.cookies.delete(COOKIE);
}

// The check of an unknown name takes as long as that of a known one: the time does not say which names exist.
const unknownAccount = Bun.password.hash(crypto.randomUUID());

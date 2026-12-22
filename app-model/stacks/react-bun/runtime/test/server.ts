// The server for the tests, on a free port, with the database of DATABASE_URL. All test files share it.
import { application } from "../src/generated/application";
import { connect, migrate } from "../src/server/database";
import { serve } from "../src/server/serve";

export const sql = connect();
await migrate(sql);
const server = serve(application, sql, 0);

// The cookie of the session.
export async function signIn(name: string, password: string) {
  const response = await send("", "/api/session", { name, password });
  if (!response.ok) throw new Error(`${name} cannot sign in: ${response.status}`);
  return response.headers.get("set-cookie")!.split(";")[0]!;
}

export function send(cookie: string, path: string, body?: Record<string, string>) {
  return fetch(new URL(path, server.url), {
    headers: { cookie, "content-type": "application/json" },
    ...(body && { method: "POST", body: JSON.stringify(body) }),
  });
}

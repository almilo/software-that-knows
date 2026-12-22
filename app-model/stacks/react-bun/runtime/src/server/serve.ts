// The server: the pages of the client, and the views and actions of the application.
import type { SQL } from "bun";
import type { ActionResult, Outcome, Page, Session } from "../api";
import type { Application, View } from "../application";
import client from "../client/index.html";
import { act } from "./actions";
import { type Account, accountOf, close, open, signIn } from "./sessions";
import { rowsOf } from "./views";

const STATUS: Record<Outcome, number> = {
  DONE: 200,
  DENIED: 403,
  NOT_FOUND: 404,
  REFUSED: 409,
  PRECONDITION_FAILED: 412,
};

export function serve(application: Application, sql: SQL, port: number) {
  return Bun.serve({
    hostname: "127.0.0.1", // Only this computer: the test data has accounts with known passwords.
    port,
    development: process.env.NODE_ENV === "development",
    routes: {
      "/api/session": {
        GET: (request) => Response.json(sessionOf(application, accountOf(request))),
        POST: async (request) => {
          const { name, password } = texts(await request.json(), ["name", "password"]);
          const account = await signIn(sql, application, name!, password!);
          if (!account) return problem(401);
          open(request, account);
          return Response.json(sessionOf(application, account));
        },
        DELETE: (request) => {
          close(request);
          return Response.json(sessionOf(application, null));
        },
      },
      "/api/views/:name": async (request) => {
        const account = accountOf(request);
        const view = application.views.find(({ name }) => name === request.params.name);
        if (!account) return problem(401);
        if (!view) return problem(404);
        if (!view.roles.includes(account.role)) return problem(403);
        return Response.json(await rowsOf(sql, view, account, new URL(request.url).searchParams.get("search") ?? ""));
      },
      "/api/actions/:name": {
        POST: async (request) => {
          const account = accountOf(request);
          const action = application.actions.find(({ name }) => name === request.params.name);
          if (!account) return problem(401);
          if (!action) return problem(404);
          const { target } = texts(await request.json(), ["target"]);
          const result: ActionResult = await act(sql, application.invariants, action, account, target!);
          return Response.json(result, { status: STATUS[result.outcome] });
        },
      },
      "/api/*": () => problem(404),
      "/*": client,
    },
    error: (error) => (error instanceof BadRequest ? problem(400) : failed(error)),
  });
}

function sessionOf({ title, views, actions }: Application, account: Account | null): Session {
  if (!account) return { title, account };
  const pages = views.filter(({ roles }) => roles.includes(account.role)).map(pageOf);
  return { title, account: { name: account.name, role: account.role, pages } };

  function pageOf({ name, label, route, columns, search, dateTimePattern, actions: names }: View): Page {
    const offered = actions.filter((action) => names.includes(action.name) && action.roles.includes(account!.role));
    return {
      name,
      label,
      route,
      columns,
      search,
      dateTimePattern,
      actions: offered.map((action) => ({ name: action.name, label: action.label })),
    };
  }
}

class BadRequest extends Error {}

function texts(body: unknown, names: string[]): Partial<Record<string, string>> {
  const values = Object.entries(body ?? {}).filter(
    ([name, value]) => names.includes(name) && typeof value === "string",
  );
  if (values.length !== names.length) throw new BadRequest();
  return Object.fromEntries(values) as Record<string, string>;
}

function problem(status: number) {
  return new Response(null, { status });
}

function failed(error: Error) {
  console.error(error); // The person sees only that it failed.
  return problem(500);
}

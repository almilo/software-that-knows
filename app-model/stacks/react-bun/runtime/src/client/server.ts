// The data of the server as React queries.
import { keepPreviousData, MutationCache, QueryCache, QueryClient, useMutation, useQuery } from "@tanstack/react-query";
import type { ActionResult, Page, Rows, Session } from "../api";

class Failed extends Error {
  constructor(readonly status: number) {
    super(status === 401 ? "The session has ended." : "The server cannot do this now. Try again later.");
  }
}

export const queryClient: QueryClient = new QueryClient({
  queryCache: new QueryCache({ onError: askWhoIsSignedIn }),
  mutationCache: new MutationCache({ onError: askWhoIsSignedIn }),
  defaultOptions: { queries: { retry: false } },
});

export function useSession() {
  return useQuery({ queryKey: ["session"], queryFn: () => ask<Session>("/api/session"), staleTime: Infinity });
}

export function useSignIn() {
  return useMutation({
    mutationFn: (body: { name: string; password: string }) => ask<Session>("/api/session", "POST", body),
    onSuccess: startSession,
  });
}

export function useSignOut() {
  return useMutation({ mutationFn: () => ask<Session>("/api/session", "DELETE"), onSuccess: startSession });
}

export function useRows({ name }: Page, search: string) {
  return useQuery({
    queryKey: ["rows", name, search],
    queryFn: () => ask<Rows>(`/api/views/${name}?${new URLSearchParams({ search })}`),
    placeholderData: keepPreviousData,
  });
}

// Every list can show what an action changes.
export function useAction() {
  return useMutation({
    mutationFn: ({ action, target }: { action: string; target: string }) =>
      ask<ActionResult>(`/api/actions/${action}`, "POST", { target }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["rows"] }),
  });
}

// Nothing of the person before stays in the browser.
function startSession(session: Session) {
  queryClient.removeQueries({ queryKey: ["rows"] });
  queryClient.setQueryData(["session"], session);
}

function askWhoIsSignedIn(error: Error) {
  if (error instanceof Failed && error.status === 401) void queryClient.invalidateQueries({ queryKey: ["session"] });
}

// An answer with content is an answer of the application, also when the application refuses an action.
async function ask<Answer>(path: string, method = "GET", body?: Record<string, string>) {
  const response = await fetch(path, {
    method,
    ...(body && { headers: { "content-type": "application/json" }, body: JSON.stringify(body) }),
  });
  if (!response.headers.get("content-type")?.startsWith("application/json")) throw new Failed(response.status);
  return (await response.json()) as Answer;
}

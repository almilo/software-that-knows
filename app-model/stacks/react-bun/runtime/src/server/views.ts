// The rows of a view for an account.
import type { SQL } from "bun";
import type { Row, Rows } from "../api";
import type { View } from "../application";
import { run } from "./database";
import type { Account } from "./sessions";

export async function rowsOf(sql: SQL, view: View, account: Account, search: string): Promise<Rows> {
  const rows = await list(search.trim());
  if (rows.length > 0) return { rows };
  const isEmpty = search.trim() === "" || (await list("")).length === 0;
  return { rows, message: isEmpty ? view.emptyText : view.noMatchText };

  function list(term: string) {
    return run<Row>(sql, view.query, { account: account.id, role: account.role, search: term });
  }
}

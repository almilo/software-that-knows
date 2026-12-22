// The database: its tables, its test data, and the transaction of an action.
import { SQL } from "bun";
import { application } from "../generated/application";
import migration from "../generated/migration.sql" with { type: "text" };
import { testData } from "../generated/test-data";
import type { Query } from "../application";

export type Database = Pick<SQL, "unsafe">;

export type TableRow = { table: string; values: Record<string, boolean | number | string> };

export function connect() {
  return new SQL(process.env.DATABASE_URL ?? "postgres://localhost:5432/postgres");
}

// Creates the tables in a database that has none.
export async function migrate(sql: SQL) {
  const [state] = (await sql`SELECT to_regclass(${application.signIn.table}) IS NOT NULL AS done`) as {
    done: boolean;
  }[];
  if (!state!.done) await sql.begin((transaction) => transaction.unsafe(migration));
}

export async function resetToTestData(sql: SQL) {
  const tables = [...new Set(testData.map(({ table }) => table))];
  await sql.unsafe(`TRUNCATE ${tables.join(", ")} CASCADE`);
  await insert(sql, testData);
}

// Inserts rows, each after the rows that it can refer to. A password is stored as a hash.
export async function insert(sql: SQL, rows: TableRow[]) {
  const stored = await Promise.all(rows.map(withHash));
  await stored.reduce(
    (before, { table, values }) => before.then(() => sql`INSERT INTO ${sql(table)} ${sql(values)}`),
    Promise.resolve(),
  );
}

export async function run<Result>(sql: Database, query: Query, values: Partial<Record<string, string>>) {
  const parameters = query.parameters.map((name) => values[name] ?? null);
  return (await sql.unsafe(query.text, parameters)) as Result[];
}

const ATTEMPTS = 10;

// The rules of the model must hold after every action, also when actions run at the same time. With the isolation
// SERIALIZABLE, PostgreSQL guarantees that the result is the same as if the actions ran one after the other, or it
// refuses one of them. That action runs again from the start.
export async function serializable<Result>(
  sql: SQL,
  action: (transaction: Database) => Promise<Result>,
  attempt = 1,
): Promise<Result> {
  try {
    return await sql.begin("ISOLATION LEVEL SERIALIZABLE", action);
  } catch (error) {
    if (attempt === ATTEMPTS || !isConflict(error)) throw error;
    await Bun.sleep(Math.random() * 5 * attempt);
    return serializable(sql, action, attempt + 1);
  }
}

// A serialization failure or a deadlock.
function isConflict(error: unknown) {
  return error instanceof SQL.PostgresError && ["40001", "40P01"].includes(error.errno ?? "");
}

const hashes = new Map<string, Promise<string>>(); // A hash is slow on purpose; the test data has the same passwords each time.

async function withHash({ table, values }: TableRow) {
  const { table: accounts, passwordColumn } = application.signIn;
  if (table !== accounts) return { table, values };
  const password = String(values[passwordColumn]);
  if (!hashes.has(password)) hashes.set(password, Bun.password.hash(password));
  return { table, values: { ...values, [passwordColumn]: await hashes.get(password)! } };
}

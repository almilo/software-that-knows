// Puts the test data back: `bun src/server/reset.ts`.
import { connect, migrate, resetToTestData } from "./database";

const sql = connect();
await migrate(sql);
await resetToTestData(sql);
await sql.end();

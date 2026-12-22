// Starts the application: `bun run start`. DATABASE_URL names the database; TEST_DATA=reset puts the test data into it.
import { application } from "../generated/application";
import { connect, migrate, resetToTestData } from "./database";
import { serve } from "./serve";

const sql = connect();
await migrate(sql);
if (process.env.TEST_DATA === "reset") await resetToTestData(sql);
const server = serve(application, sql, Number(process.env.PORT ?? 8080));
console.log(`${application.title}: http://localhost:${server.port}`);

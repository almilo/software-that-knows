// The scenarios that the generator writes (src/generated/scenarios.ts).
import type { Outcome } from "../src/api";
import type { TableRow } from "../src/server/database";

// notGenerated: the scenarios with a view or an action that the use cases do not have.
export type Scenarios = { generated: Scenario[]; notGenerated: string[] };

export type Scenario = { name: string; given: TableRow[]; steps: Step[] };

// One of act and open.
export type Step = { signIn: { name: string; password: string }; act?: Act; open?: Open };

export type Act = { action: string; target: number; outcome: Outcome; messages: string[] };

export type Open = { view: string; search?: string; rows: string[][]; message?: string };

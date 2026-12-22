// What the server and the client say to each other.
import type { View } from "./application";

export type Row = { id: string } & Record<string, number | string | null>;

// message: the text in the place of the rows, when there are none.
export type Rows = { rows: Row[]; message?: string };

export type Outcome = "DENIED" | "DONE" | "NOT_FOUND" | "PRECONDITION_FAILED" | "REFUSED";

export type ActionResult = { outcome: Outcome; message: string };

// A view as the client shows it, with the actions of the role.
export type Page = Pick<View, "columns" | "dateTimePattern" | "label" | "name" | "route" | "search"> & {
  actions: { name: string; label: string }[];
};

// account: the person who is signed in, with the pages of the role.
export type Session = { title: string; account: { name: string; role: string; pages: Page[] } | null };

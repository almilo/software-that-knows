// The application that the generator writes from a knowledge model (src/generated/application.ts).
export type Application = {
  title: string;
  signIn: { table: string; passwordColumn: string; query: Query };
  views: View[];
  actions: Action[];
  invariants: Invariant[];
};

export type Parameter = "account" | "name" | "now" | "role" | "search" | "target";

// An SQL text; the values of $1, $2, ... are those of the parameters.
export type Query = { text: string; parameters: Parameter[] };

export type Column = { field: string; header: string; type: "dateTime" | "number" | "text" };

// emptyText: the account can see no row at all; noMatchText: it can see rows, but none agrees with the search text.
export type View = {
  name: string;
  label: string;
  route: string;
  roles: string[];
  columns: Column[];
  search: boolean;
  query: Query;
  emptyText: string;
  noMatchText: string;
  dateTimePattern?: string;
  actions: string[];
};

export type Action = {
  name: string;
  label: string;
  roles: string[];
  found: Query;
  preconditions: Query[];
  effect: Query[];
  confirmation?: { text: string; values?: Query };
};

// A rule that reads more than one row (the others are constraints of the tables). The query finds its violations.
export type Invariant = { message: string; violations: Query };

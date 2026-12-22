// Generated from the knowledge model. Do not change it here: change the model, and generate again.
import type { TableRow } from "../server/database";

export const testData: TableRow[] = [
  {
    table: "account",
    values: {
      id: 901,
      password_hash: "no-password",
      role: "MEMBER",
      username: "uc001-reader-1",
    },
  },
  {
    table: "account",
    values: {
      id: 902,
      password_hash: "no-password",
      role: "MEMBER",
      username: "uc001-reader-2",
    },
  },
  {
    table: "account",
    values: {
      id: 911,
      password_hash: "alice",
      role: "MEMBER",
      username: "alice",
    },
  },
  {
    table: "account",
    values: {
      id: 912,
      password_hash: "bob",
      role: "MEMBER",
      username: "bob",
    },
  },
  {
    table: "account",
    values: {
      id: 913,
      password_hash: "carla",
      role: "MEMBER",
      username: "carla",
    },
  },
  {
    table: "account",
    values: {
      id: 921,
      password_hash: "dora",
      role: "MEMBER",
      username: "dora",
    },
  },
  {
    table: "account",
    values: {
      password_hash: "librarian",
      role: "LIBRARIAN",
      username: "librarian",
    },
  },
  {
    table: "book",
    values: {
      id: 901,
      author: "Michael Feathers",
      copies: 1,
      isbn: "9780131177055",
      title: "Working Effectively with Legacy Code",
    },
  },
  {
    table: "book",
    values: {
      id: 902,
      author: "David Thomas",
      copies: 2,
      isbn: "9780135957059",
      title: "The Pragmatic Programmer",
    },
  },
  {
    table: "book",
    values: {
      id: 903,
      author: "Martin Fowler",
      copies: 1,
      isbn: "9780201485677",
      title: "Refactoring",
    },
  },
  {
    table: "book",
    values: {
      id: 904,
      author: "Kent Beck",
      copies: 1,
      isbn: "9780321278654",
      title: "eXtreme Programming Explained",
    },
  },
  {
    table: "book",
    values: {
      id: 905,
      author: "Andrew Hunt",
      copies: 1,
      isbn: "9780201616224",
      title: "The Pragmatic Programmer",
    },
  },
  {
    table: "book",
    values: {
      id: 906,
      author: "Eric Evans",
      copies: 2,
      isbn: "9780321125217",
      title: "Domain-Driven Design",
    },
  },
  {
    table: "book",
    values: {
      id: 907,
      author: "Martin Fowler",
      copies: 4,
      isbn: "9780134757599",
      title: "Refactoring",
    },
  },
  {
    table: "book",
    values: {
      id: 908,
      author: "Robert C. Martin",
      copies: 3,
      isbn: "9780132350884",
      title: "Clean Code",
    },
  },
  {
    table: "book",
    values: {
      id: 911,
      author: "Joshua Bloch",
      copies: 2,
      isbn: "9780134685991",
      title: "Effective Java",
    },
  },
  {
    table: "book",
    values: {
      id: 912,
      author: "Steve Freeman",
      copies: 2,
      isbn: "9780321503626",
      title: "Growing Object-Oriented Software, Guided by Tests",
    },
  },
  {
    table: "book",
    values: {
      id: 913,
      author: "Brian Goetz",
      copies: 2,
      isbn: "9780321349606",
      title: "Java Concurrency in Practice",
    },
  },
  {
    table: "book",
    values: {
      id: 914,
      author: "Michael T. Nygard",
      copies: 2,
      isbn: "9781680502398",
      title: "Release It!",
    },
  },
  {
    table: "book",
    values: {
      id: 915,
      author: "Kent Beck",
      copies: 2,
      isbn: "9780321146533",
      title: "Test-Driven Development",
    },
  },
  {
    table: "book",
    values: {
      id: 916,
      author: "Frederick P. Brooks",
      copies: 2,
      isbn: "9780201835953",
      title: "The Mythical Man-Month",
    },
  },
  {
    table: "book",
    values: {
      id: 921,
      author: "Gojko Adzic",
      copies: 1,
      isbn: "9781617290084",
      title: "Specification by Example",
    },
  },
  {
    table: "book",
    values: {
      id: 922,
      author: "Jeff Patton",
      copies: 2,
      isbn: "9781491904909",
      title: "User Story Mapping",
    },
  },
  {
    table: "member",
    values: {
      id: 901,
      account_id: 901,
      email: "uma.reader@example.com",
      name: "Uma Reader",
    },
  },
  {
    table: "member",
    values: {
      id: 902,
      account_id: 902,
      email: "ben.reader@example.com",
      name: "Ben Reader",
    },
  },
  {
    table: "member",
    values: {
      id: 911,
      account_id: 911,
      email: "alice.keller@example.com",
      name: "Alice Keller",
    },
  },
  {
    table: "member",
    values: {
      id: 912,
      account_id: 912,
      email: "bob.meier@example.com",
      name: "Bob Meier",
    },
  },
  {
    table: "member",
    values: {
      id: 913,
      account_id: 913,
      email: "carla.rossi@example.com",
      name: "Carla Rossi",
    },
  },
  {
    table: "member",
    values: {
      id: 921,
      account_id: 921,
      email: "dora.weber@example.com",
      name: "Dora Weber",
    },
  },
  {
    table: "loan",
    values: {
      id: 901,
      book_id: 908,
      borrowed_at: "2026-09-07T10:00:00",
      member_id: 901,
    },
  },
  {
    table: "loan",
    values: {
      id: 902,
      book_id: 908,
      borrowed_at: "2026-08-06T09:30:00",
      member_id: 902,
      returned_at: "2026-08-20T16:00:00",
    },
  },
  {
    table: "loan",
    values: {
      id: 903,
      book_id: 906,
      borrowed_at: "2026-09-15T14:00:00",
      member_id: 901,
    },
  },
  {
    table: "loan",
    values: {
      id: 904,
      book_id: 906,
      borrowed_at: "2026-09-17T11:15:00",
      member_id: 902,
    },
  },
  {
    table: "loan",
    values: {
      id: 911,
      book_id: 911,
      borrowed_at: "2026-09-07T10:00:00",
      member_id: 912,
    },
  },
  {
    table: "loan",
    values: {
      id: 912,
      book_id: 912,
      borrowed_at: "2026-09-07T10:05:00",
      member_id: 912,
    },
  },
  {
    table: "loan",
    values: {
      id: 913,
      book_id: 913,
      borrowed_at: "2026-09-08T15:20:00",
      member_id: 912,
    },
  },
  {
    table: "loan",
    values: {
      id: 914,
      book_id: 914,
      borrowed_at: "2026-09-08T15:25:00",
      member_id: 912,
    },
  },
  {
    table: "loan",
    values: {
      id: 915,
      book_id: 915,
      borrowed_at: "2026-09-08T15:30:00",
      member_id: 912,
    },
  },
  {
    table: "loan",
    values: {
      id: 916,
      book_id: 916,
      borrowed_at: "2026-09-09T09:30:00",
      member_id: 913,
    },
  },
  {
    table: "loan",
    values: {
      id: 921,
      book_id: 921,
      borrowed_at: "2026-09-10T11:00:00",
      member_id: 921,
    },
  },
  {
    table: "loan",
    values: {
      id: 922,
      book_id: 922,
      borrowed_at: "2026-09-12T17:45:00",
      member_id: 921,
    },
  },
  {
    table: "loan",
    values: {
      id: 923,
      book_id: 922,
      borrowed_at: "2026-07-01T09:00:00",
      member_id: 921,
      returned_at: "2026-07-15T10:30:00",
    },
  },
];

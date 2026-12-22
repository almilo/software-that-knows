// Generated from the knowledge model. Do not change it here: change the model, and generate again.
import type { Application } from "../application";

export const application: Application = {
  title: "Book Library",
  signIn: {
    table: "account",
    passwordColumn: "password_hash",
    query: {
      text: "SELECT id, username AS name, password_hash AS password, role AS role FROM account WHERE username = $1",
      parameters: ["name"],
    },
  },
  views: [
    {
      name: "SearchCatalog",
      label: "Catalog",
      route: "catalog",
      roles: ["LIBRARIAN", "MEMBER"],
      columns: [
        {
          field: "title",
          header: "Title",
          type: "text",
        },
        {
          field: "author",
          header: "Author",
          type: "text",
        },
        {
          field: "isbn",
          header: "ISBN",
          type: "text",
        },
        {
          field: "availableCopies",
          header: "Available Copies",
          type: "number",
        },
      ],
      search: true,
      query: {
        text: 'SELECT book_derived.id, book_derived.title AS "title", book_derived.author AS "author", book_derived.isbn AS "isbn", book_derived.available_copies AS "availableCopies" FROM book_derived WHERE (CAST($1 AS TEXT) = \'\' OR strpos(lower(book_derived.title), lower(CAST($1 AS TEXT))) > 0 OR strpos(lower(book_derived.author), lower(CAST($1 AS TEXT))) > 0 OR strpos(lower(book_derived.isbn), lower(CAST($1 AS TEXT))) > 0) ORDER BY book_derived.title COLLATE app_ordering_ignore_case, book_derived.author COLLATE app_ordering_ignore_case, book_derived.isbn COLLATE app_ordering, book_derived.id',
        parameters: ["search"],
      },
      emptyText: "The catalog contains no books yet.",
      noMatchText: "No books match your search.",
      actions: ["BorrowBook"],
    },
    {
      name: "ReturnBooks",
      label: "Return book",
      route: "return-book",
      roles: ["MEMBER"],
      columns: [
        {
          field: "title",
          header: "Title",
          type: "text",
        },
        {
          field: "author",
          header: "Author",
          type: "text",
        },
        {
          field: "borrowedAt",
          header: "Borrowed",
          type: "dateTime",
        },
      ],
      search: false,
      query: {
        text: 'SELECT loan.id, (SELECT book_1.title FROM book book_1 WHERE book_1.id = loan.book_id) AS "title", (SELECT book_1.author FROM book book_1 WHERE book_1.id = loan.book_id) AS "author", to_char(loan.borrowed_at, \'YYYY-MM-DD"T"HH24:MI:SS\') AS "borrowedAt" FROM loan WHERE ((CAST($1 AS TEXT) = \'MEMBER\' AND EXISTS (SELECT 1 FROM member member_1 WHERE member_1.id = loan.member_id AND member_1.account_id = CAST($2 AS BIGINT)))) AND loan.returned_at IS NULL ORDER BY loan.borrowed_at, loan.id',
        parameters: ["role", "account"],
      },
      emptyText: "You have no books at home.",
      noMatchText: "You have no books at home.",
      dateTimePattern: "yyyy-MM-dd HH:mm",
      actions: ["ReturnBook"],
    },
  ],
  actions: [
    {
      name: "BorrowBook",
      label: "Borrow",
      roles: ["MEMBER"],
      found: {
        text: "SELECT EXISTS (SELECT 1 FROM book this_0 WHERE this_0.id = CAST($1 AS BIGINT) AND ((CAST($2 AS TEXT) = 'MEMBER')))",
        parameters: ["target", "role"],
      },
      preconditions: [
        {
          text: "SELECT EXISTS (SELECT 1 FROM book book_1, member member_2 WHERE book_1.id = CAST($1 AS BIGINT) AND member_2.account_id = CAST($2 AS BIGINT))",
          parameters: ["target", "account"],
        },
      ],
      effect: [
        {
          text: "INSERT INTO loan (book_id, member_id, borrowed_at) SELECT book_1.id, member_2.id, CAST($1 AS TIMESTAMP) FROM book book_1, member member_2 WHERE book_1.id = CAST($2 AS BIGINT) AND member_2.account_id = CAST($3 AS BIGINT)",
          parameters: ["now", "target", "account"],
        },
      ],
      confirmation: {
        text: "You borrowed {?title}.",
        values: {
          text: "SELECT book_1.title AS title FROM book book_1 WHERE book_1.id = CAST($1 AS BIGINT)",
          parameters: ["target"],
        },
      },
    },
    {
      name: "ReturnBook",
      label: "Return",
      roles: ["MEMBER"],
      found: {
        text: "SELECT EXISTS (SELECT 1 FROM loan this_0 WHERE this_0.id = CAST($1 AS BIGINT) AND ((CAST($2 AS TEXT) = 'MEMBER' AND EXISTS (SELECT 1 FROM member member_1 WHERE member_1.id = this_0.member_id AND member_1.account_id = CAST($3 AS BIGINT)))) AND this_0.returned_at IS NULL)",
        parameters: ["target", "role", "account"],
      },
      preconditions: [],
      effect: [
        {
          text: "UPDATE loan AS loan_1 SET returned_at = CAST($1 AS TIMESTAMP) WHERE loan_1.id = CAST($2 AS BIGINT)",
          parameters: ["now", "target"],
        },
      ],
      confirmation: {
        text: "You returned {?title}.",
        values: {
          text: "SELECT book_2.title AS title FROM loan loan_1, book book_2 WHERE loan_1.id = CAST($1 AS BIGINT) AND book_2.id = loan_1.book_id",
          parameters: ["target"],
        },
      },
    },
  ],
  invariants: [
    {
      message: "All copies of {?title} are on loan.",
      violations: {
        text: "SELECT book_1.title AS title FROM book book_1 WHERE (((book_1.copies - (SELECT count(*) FROM loan loan_2 WHERE loan_2.book_id = book_1.id AND loan_2.returned_at IS NULL))) < 0)",
        parameters: [],
      },
    },
    {
      message: "Only a user account with the role Member can have a member record.",
      violations: {
        text: "SELECT 1 FROM member member_1, account account_2 WHERE account_2.id = member_1.account_id AND (account_2.role <> 'MEMBER')",
        parameters: [],
      },
    },
    {
      message: "You already have {?title} at home.",
      violations: {
        text: "SELECT book_2.title AS title FROM loan loan_1, book book_2, member member_3, loan loan_4 WHERE loan_1.returned_at IS NULL AND book_2.id = loan_1.book_id AND member_3.id = loan_1.member_id AND loan_4.book_id = book_2.id AND loan_4.returned_at IS NULL AND loan_4.member_id = member_3.id AND (loan_4.id <> loan_1.id)",
        parameters: [],
      },
    },
    {
      message: "You have five books at home. Return one before you borrow another.",
      violations: {
        text: "SELECT 1 FROM member member_1, loan loan_2 WHERE loan_2.member_id = member_1.id AND loan_2.returned_at IS NULL GROUP BY member_1.id HAVING (count(*) > 5)",
        parameters: [],
      },
    },
  ],
};

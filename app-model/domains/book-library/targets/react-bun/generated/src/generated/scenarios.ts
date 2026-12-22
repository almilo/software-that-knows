// Generated from the knowledge model. Do not change it here: change the model, and generate again.
import type { Scenarios } from "../../test/scenarios";

export const scenarios: Scenarios = {
  generated: [
    {
      name: "catalog_lists_all_books",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Domain-Driven Design", "Eric Evans", "9780321125217", "0"],
              ["Effective Java", "Joshua Bloch", "9780134685991", "1"],
              ["eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"],
              ["Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626", "1"],
              ["Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"],
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
              ["Release It!", "Michael T. Nygard", "9781680502398", "1"],
              ["Specification by Example", "Gojko Adzic", "9781617290084", "0"],
              ["Test-Driven Development", "Kent Beck", "9780321146533", "1"],
              ["The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"],
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "2"],
              ["User Story Mapping", "Jeff Patton", "9781491904909", "1"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "clearing_the_search_lists_all_books",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "code",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
            ],
          },
        },
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Domain-Driven Design", "Eric Evans", "9780321125217", "0"],
              ["Effective Java", "Joshua Bloch", "9780134685991", "1"],
              ["eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"],
              ["Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626", "1"],
              ["Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"],
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
              ["Release It!", "Michael T. Nygard", "9781680502398", "1"],
              ["Specification by Example", "Gojko Adzic", "9781617290084", "0"],
              ["Test-Driven Development", "Kent Beck", "9780321146533", "1"],
              ["The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"],
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "2"],
              ["User Story Mapping", "Jeff Patton", "9781491904909", "1"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "matching_books_keep_the_order",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "Martin",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "search_matches_a_part_of_the_isbn",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "0321125217",
            rows: [["Domain-Driven Design", "Eric Evans", "9780321125217", "0"]],
          },
        },
      ],
    },
    {
      name: "search_matches_the_author_ignoring_case",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "FOWLER",
            rows: [
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "search_matches_the_title",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "code",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "search_of_only_spaces_lists_all_books",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "   ",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Domain-Driven Design", "Eric Evans", "9780321125217", "0"],
              ["Effective Java", "Joshua Bloch", "9780134685991", "1"],
              ["eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"],
              ["Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626", "1"],
              ["Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"],
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
              ["Release It!", "Michael T. Nygard", "9781680502398", "1"],
              ["Specification by Example", "Gojko Adzic", "9781617290084", "0"],
              ["Test-Driven Development", "Kent Beck", "9780321146533", "1"],
              ["The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"],
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "2"],
              ["User Story Mapping", "Jeff Patton", "9781491904909", "1"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "search_without_a_match",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "no such book",
            rows: [],
            message: "No books match your search.",
          },
        },
      ],
    },
    {
      name: "librarian_reaches_the_catalog",
      given: [],
      steps: [
        {
          signIn: {
            name: "librarian",
            password: "librarian",
          },
          open: {
            view: "SearchCatalog",
            search: "",
            rows: [
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Domain-Driven Design", "Eric Evans", "9780321125217", "0"],
              ["Effective Java", "Joshua Bloch", "9780134685991", "1"],
              ["eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"],
              ["Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626", "1"],
              ["Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"],
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
              ["Release It!", "Michael T. Nygard", "9781680502398", "1"],
              ["Specification by Example", "Gojko Adzic", "9781617290084", "0"],
              ["Test-Driven Development", "Kent Beck", "9780321146533", "1"],
              ["The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"],
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "2"],
              ["User Story Mapping", "Jeff Patton", "9781491904909", "1"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "spaces_around_the_search_term_are_ignored",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "  fowler  ",
            rows: [
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "titles_follow_the_unicode_root_collation",
      given: [
        {
          table: "book",
          values: {
            id: 951,
            author: "Robert M. Pirsig",
            copies: 1,
            isbn: "9780060839871",
            title: "Zen and the Art of Motorcycle Maintenance",
          },
        },
        {
          table: "book",
          values: {
            id: 952,
            author: "Anna Weiss",
            copies: 1,
            isbn: "9783161484100",
            title: "Ölberg",
          },
        },
        {
          table: "book",
          values: {
            id: 953,
            author: "Aaron Able",
            copies: 1,
            isbn: "9780306406157",
            title: "clean code",
          },
        },
      ],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "",
            rows: [
              ["clean code", "Aaron Able", "9780306406157", "1"],
              ["Clean Code", "Robert C. Martin", "9780132350884", "2"],
              ["Domain-Driven Design", "Eric Evans", "9780321125217", "0"],
              ["Effective Java", "Joshua Bloch", "9780134685991", "1"],
              ["eXtreme Programming Explained", "Kent Beck", "9780321278654", "1"],
              ["Growing Object-Oriented Software, Guided by Tests", "Steve Freeman", "9780321503626", "1"],
              ["Java Concurrency in Practice", "Brian Goetz", "9780321349606", "1"],
              ["Ölberg", "Anna Weiss", "9783161484100", "1"],
              ["Refactoring", "Martin Fowler", "9780134757599", "4"],
              ["Refactoring", "Martin Fowler", "9780201485677", "1"],
              ["Release It!", "Michael T. Nygard", "9781680502398", "1"],
              ["Specification by Example", "Gojko Adzic", "9781617290084", "0"],
              ["Test-Driven Development", "Kent Beck", "9780321146533", "1"],
              ["The Mythical Man-Month", "Frederick P. Brooks", "9780201835953", "1"],
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "2"],
              ["User Story Mapping", "Jeff Patton", "9781491904909", "1"],
              ["Working Effectively with Legacy Code", "Michael Feathers", "9780131177055", "1"],
              ["Zen and the Art of Motorcycle Maintenance", "Robert M. Pirsig", "9780060839871", "1"],
            ],
          },
        },
      ],
    },
    {
      name: "librarian_cannot_borrow",
      given: [],
      steps: [
        {
          signIn: {
            name: "librarian",
            password: "librarian",
          },
          act: {
            action: "BorrowBook",
            target: 902,
            outcome: "DENIED",
            messages: [],
          },
        },
      ],
    },
    {
      name: "account_without_a_member_record",
      given: [
        {
          table: "account",
          values: {
            id: 999,
            password_hash: "nomember",
            role: "MEMBER",
            username: "nomember",
          },
        },
      ],
      steps: [
        {
          signIn: {
            name: "nomember",
            password: "nomember",
          },
          act: {
            action: "BorrowBook",
            target: 902,
            outcome: "PRECONDITION_FAILED",
            messages: [],
          },
        },
      ],
    },
    {
      name: "book_already_borrowed",
      given: [],
      steps: [
        {
          signIn: {
            name: "carla",
            password: "carla",
          },
          act: {
            action: "BorrowBook",
            target: 916,
            outcome: "REFUSED",
            messages: ["You already have The Mythical Man-Month at home."],
          },
        },
      ],
    },
    {
      name: "no_copy_available",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          act: {
            action: "BorrowBook",
            target: 906,
            outcome: "REFUSED",
            messages: ["All copies of Domain-Driven Design are on loan."],
          },
        },
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "Domain",
            rows: [["Domain-Driven Design", "Eric Evans", "9780321125217", "0"]],
          },
        },
      ],
    },
    {
      name: "member_borrows_a_book",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          act: {
            action: "BorrowBook",
            target: 902,
            outcome: "DONE",
            messages: ["You borrowed The Pragmatic Programmer."],
          },
        },
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "SearchCatalog",
            search: "Pragmatic",
            rows: [
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "1"],
            ],
          },
        },
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "ReturnBooks",
            rows: [["The Pragmatic Programmer", "David Thomas", "{now}"]],
          },
        },
      ],
    },
    {
      name: "loan_limit_reached",
      given: [],
      steps: [
        {
          signIn: {
            name: "bob",
            password: "bob",
          },
          act: {
            action: "BorrowBook",
            target: 902,
            outcome: "REFUSED",
            messages: ["You have five books at home. Return one before you borrow another."],
          },
        },
        {
          signIn: {
            name: "bob",
            password: "bob",
          },
          open: {
            view: "SearchCatalog",
            search: "Pragmatic",
            rows: [
              ["The Pragmatic Programmer", "Andrew Hunt", "9780201616224", "1"],
              ["The Pragmatic Programmer", "David Thomas", "9780135957059", "2"],
            ],
          },
        },
      ],
    },
    {
      name: "returned_loan",
      given: [],
      steps: [
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          act: {
            action: "ReturnBook",
            target: 923,
            outcome: "NOT_FOUND",
            messages: [],
          },
        },
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          open: {
            view: "ReturnBooks",
            rows: [
              ["Specification by Example", "Gojko Adzic", "2026-09-10T11:00:00"],
              ["User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00"],
            ],
          },
        },
      ],
    },
    {
      name: "borrow_again_after_the_return",
      given: [],
      steps: [
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          act: {
            action: "ReturnBook",
            target: 921,
            outcome: "DONE",
            messages: ["You returned Specification by Example."],
          },
        },
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          act: {
            action: "BorrowBook",
            target: 921,
            outcome: "DONE",
            messages: ["You borrowed Specification by Example."],
          },
        },
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          open: {
            view: "ReturnBooks",
            rows: [
              ["User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00"],
              ["Specification by Example", "Gojko Adzic", "{now}"],
            ],
          },
        },
      ],
    },
    {
      name: "member_returns_a_book",
      given: [],
      steps: [
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          act: {
            action: "ReturnBook",
            target: 921,
            outcome: "DONE",
            messages: ["You returned Specification by Example."],
          },
        },
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          open: {
            view: "ReturnBooks",
            rows: [["User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00"]],
          },
        },
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          open: {
            view: "SearchCatalog",
            search: "Specification",
            rows: [["Specification by Example", "Gojko Adzic", "9781617290084", "1"]],
          },
        },
      ],
    },
    {
      name: "member_without_an_active_loan",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          open: {
            view: "ReturnBooks",
            rows: [],
            message: "You have no books at home.",
          },
        },
      ],
    },
    {
      name: "return_view_lists_the_active_loans",
      given: [],
      steps: [
        {
          signIn: {
            name: "dora",
            password: "dora",
          },
          open: {
            view: "ReturnBooks",
            rows: [
              ["Specification by Example", "Gojko Adzic", "2026-09-10T11:00:00"],
              ["User Story Mapping", "Jeff Patton", "2026-09-12T17:45:00"],
            ],
          },
        },
      ],
    },
    {
      name: "loan_of_another_member",
      given: [],
      steps: [
        {
          signIn: {
            name: "alice",
            password: "alice",
          },
          act: {
            action: "ReturnBook",
            target: 921,
            outcome: "NOT_FOUND",
            messages: [],
          },
        },
      ],
    },
  ],
  notGenerated: [],
};

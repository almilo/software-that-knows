# The domain in words

Generated from the domain model. Do not edit.

## Book

- **Title**: text, always there, at least 1 character(s), at most 200 characters. <sub>OQ-009, S-EM-Book</sub>
- **Author**: text, always there, at least 1 character(s), at most 200 characters. *Several authors are separated by commas.* <sub>OQ-005, S-EM-Book</sub>
- **ISBN**: text, always there, has the form `^[0-9]{13}$`. *The ISBN-13: 13 digits without hyphens.* <sub>S-EM-Book</sub>
- **Copies**: whole number, always there, not less than 1, not more than 999. <sub>OQ-007, S-EM-Book</sub>
- **Available Copies**: whole number, calculated. <sub>FR-002, S-UC001-BR003, S-UC001-Main</sub>

A person knows a book by **Title** and **Author**. Two books never have the same **ISBN**.

**Available Copies** of a book is **Copies** minus the number of its active loans.

**Always true:**

- **Available Copies** of a book is 0 or more. <sub>S-EM-Loan, S-UC002-A1, S-UC002-BR001</sub>
- ⚠️ An ISBN ends with a valid check digit. <sub>S-EM-Book</sub> **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this ?isbn WHERE {
        $this lib:isbn ?isbn FILTER (REGEX(?isbn, "^[0-9]{13}$"))
        BIND (xsd:integer(SUBSTR(?isbn, 1, 1)) + 3 * xsd:integer(SUBSTR(?isbn, 2, 1))
            + xsd:integer(SUBSTR(?isbn, 3, 1)) + 3 * xsd:integer(SUBSTR(?isbn, 4, 1))
            + xsd:integer(SUBSTR(?isbn, 5, 1)) + 3 * xsd:integer(SUBSTR(?isbn, 6, 1))
            + xsd:integer(SUBSTR(?isbn, 7, 1)) + 3 * xsd:integer(SUBSTR(?isbn, 8, 1))
            + xsd:integer(SUBSTR(?isbn, 9, 1)) + 3 * xsd:integer(SUBSTR(?isbn, 10, 1))
            + xsd:integer(SUBSTR(?isbn, 11, 1)) + 3 * xsd:integer(SUBSTR(?isbn, 12, 1))
            + xsd:integer(SUBSTR(?isbn, 13, 1)) AS ?sum)
        FILTER (?sum - 10 * FLOOR(?sum / 10) != 0)
      }
  ```

## Loan

- **Book**: a book, always there. <sub>NFR-007, S-EM-Loan</sub>
- **Member**: a member, always there. <sub>NFR-007, S-EM-Loan</sub>
- **Borrowed**: date and time, always there, the time when the loan begins. <sub>NFR-007, S-EM-Loan</sub>
- **Returned**: date and time, can be missing, the time when the loan ends. <sub>NFR-007, S-EM-Loan</sub>

The word **active**: a loan that is not returned. <sub>S-Glossary-ActiveLoan</sub>

**Always true:**

- For the same **Member** and the same **Book**, there is at most 1 active loan. <sub>S-EM-Loan, S-UC002-A2, S-UC002-BR002</sub>
- **Returned** of a loan is not before **Borrowed**. <sub>S-EM-Loan</sub>

## Member

- **Name**: text, always there, at least 1 character(s), at most 100 characters. *The full name of the member.* <sub>OQ-006, S-EM-Member</sub>
- **Email**: text, always there, at most 100 characters, has the form `^[^@\s]+@[^@\s]*\.[^@\s]*$`. <sub>OQ-010, OQ-014, S-EM-Member</sub>

A person knows a member by **Name**. Two members never have the same **Email**.

**Always true:**

- A member has at most 5 active loans. <sub>S-UC002-A3, S-UC002-BR003</sub>

## Librarian

The model says nothing more about a librarian.

Nobody is a librarian and a member at the same time.

## What people do

**Borrow** <sub>FR-003, NFR-005, OQ-017, S-UC002-Main</sub>

- A member does this to a book.
- A loan begins.

**Return** <sub>FR-004, NFR-005, OQ-015, S-UC003-BR002, S-UC003-Main</sub>

- A member does this to a loan.
- Only the person who is **Member** of the loan can do it.
- The loan ends. It stays as history.

**Search the catalog** <sub>FR-001, FR-007, S-UC001-Main</sub>

- A librarian or a member looks at the books. Nothing changes.

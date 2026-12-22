-- Generated from the knowledge model by MigrationGenerator. Do not change it here: change the
-- model, and generate again.

-- app:unicodeRoot: the Unicode root collation; without case for app:ignoreCase.
CREATE COLLATION app_ordering (provider = icu, locale = 'und');
CREATE COLLATION app_ordering_ignore_case (provider = icu, locale = 'und-u-ks-level2', deterministic = false);

CREATE SEQUENCE account_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE account
(
    id           BIGINT        DEFAULT nextval('account_seq') PRIMARY KEY,
    username     VARCHAR(60)   NOT NULL,
    password_hash TEXT          NOT NULL,
    role         TEXT          NOT NULL,
    CONSTRAINT account_username_uk UNIQUE (username),
    CONSTRAINT account_username_ck CHECK (char_length(username) >= 1),
    CONSTRAINT account_password_hash_ck CHECK (char_length(password_hash) >= 1),
    CONSTRAINT account_role_ck CHECK (role IN ('LIBRARIAN', 'MEMBER'))
);

CREATE SEQUENCE book_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE book
(
    id           BIGINT        DEFAULT nextval('book_seq') PRIMARY KEY,
    title        VARCHAR(200)  NOT NULL,
    author       VARCHAR(200)  NOT NULL,
    isbn         TEXT          NOT NULL,
    copies       INTEGER       NOT NULL,
    CONSTRAINT book_title_ck CHECK (char_length(title) >= 1),
    CONSTRAINT book_author_ck CHECK (char_length(author) >= 1),
    CONSTRAINT book_isbn_uk UNIQUE (isbn),
    CONSTRAINT book_isbn_ck CHECK (isbn ~ '^[0-9]{13}$'),
    CONSTRAINT book_copies_ck CHECK (copies >= 1 AND copies <= 999),
    -- The ISBN {?isbn} does not end with a valid ISBN-13 check digit.
    CONSTRAINT book_invariant_1_ck CHECK (NOT ((isbn ~ '^[0-9]{13}$') AND ((((((((((((((CAST(substr(isbn, 1, 1) AS INTEGER) + (3 * CAST(substr(isbn, 2, 1) AS INTEGER))) + CAST(substr(isbn, 3, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 4, 1) AS INTEGER))) + CAST(substr(isbn, 5, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 6, 1) AS INTEGER))) + CAST(substr(isbn, 7, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 8, 1) AS INTEGER))) + CAST(substr(isbn, 9, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 10, 1) AS INTEGER))) + CAST(substr(isbn, 11, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 12, 1) AS INTEGER))) + CAST(substr(isbn, 13, 1) AS INTEGER)) - (10 * floor((CAST(((((((((((((CAST(substr(isbn, 1, 1) AS INTEGER) + (3 * CAST(substr(isbn, 2, 1) AS INTEGER))) + CAST(substr(isbn, 3, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 4, 1) AS INTEGER))) + CAST(substr(isbn, 5, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 6, 1) AS INTEGER))) + CAST(substr(isbn, 7, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 8, 1) AS INTEGER))) + CAST(substr(isbn, 9, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 10, 1) AS INTEGER))) + CAST(substr(isbn, 11, 1) AS INTEGER)) + (3 * CAST(substr(isbn, 12, 1) AS INTEGER))) + CAST(substr(isbn, 13, 1) AS INTEGER)) AS NUMERIC) / 10)))) <> 0)))
);
-- The invariant "All copies of {?title} are on loan." reads other rows: the actions check it (Invariants).

CREATE SEQUENCE member_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE member
(
    id           BIGINT        DEFAULT nextval('member_seq') PRIMARY KEY,
    name         VARCHAR(100)  NOT NULL,
    email        VARCHAR(100)  NOT NULL,
    account_id   BIGINT        NOT NULL,
    CONSTRAINT member_name_ck CHECK (char_length(name) >= 1),
    CONSTRAINT member_email_uk UNIQUE (email),
    CONSTRAINT member_email_ck CHECK (email ~ '^[^@\s]+@[^@\s]*\.[^@\s]*$'),
    CONSTRAINT member_account_id_fk FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT member_account_id_uk UNIQUE (account_id)
);
-- The invariant "Only a user account with the role Member can have a member record." reads other rows: the actions check it (Invariants).
-- The invariant "You have five books at home. Return one before you borrow another." reads other rows: the actions check it (Invariants).

CREATE SEQUENCE loan_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE loan
(
    id           BIGINT        DEFAULT nextval('loan_seq') PRIMARY KEY,
    book_id      BIGINT        NOT NULL,
    member_id    BIGINT        NOT NULL,
    borrowed_at  TIMESTAMP     NOT NULL,
    returned_at  TIMESTAMP,
    CONSTRAINT loan_book_id_fk FOREIGN KEY (book_id) REFERENCES book (id),
    CONSTRAINT loan_member_id_fk FOREIGN KEY (member_id) REFERENCES member (id),
    -- A book is returned after it was borrowed.
    CONSTRAINT loan_invariant_1_ck CHECK (NOT (returned_at IS NOT NULL AND (returned_at < borrowed_at)))
);
-- The invariant "You already have {?title} at home." reads other rows: the actions check it (Invariants).

-- book with its derived values.
CREATE VIEW book_derived AS
SELECT book.*,
       CAST((book.copies - (SELECT count(*) FROM loan loan_1 WHERE loan_1.book_id = book.id AND loan_1.returned_at IS NULL)) AS INTEGER) AS available_copies
FROM book;


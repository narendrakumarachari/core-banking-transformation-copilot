-- NEW bank system (modern core). Upload this as the MODERN schema.

CREATE TABLE customers (
    customer_id     CHAR(10)     PRIMARY KEY,
    customer_name   VARCHAR(50)  NOT NULL,
    date_of_birth   DATE,
    email           VARCHAR(100),
    phone           VARCHAR(20),
    email_verified  BOOLEAN      NOT NULL,
    created_at      TIMESTAMP    NOT NULL
);

CREATE TABLE accounts (
    account_number  CHAR(12)      PRIMARY KEY,
    account_type    CHAR(2),
    ledger_balance  DECIMAL(19,2) NOT NULL,
    int_rate        INT,
    open_date       DATE          NOT NULL
);

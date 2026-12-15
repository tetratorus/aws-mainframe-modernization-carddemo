-- CardDemo VSAM Datasets -> PostgreSQL / H2(PostgreSQL-mode) Schema
-- All COBOL COMP-3 / signed decimal fields use NUMERIC for exact decimal precision.

-- ACCTDAT (CVACT01Y.cpy, RECLN 300)
CREATE TABLE accounts (
    acct_id            BIGINT         PRIMARY KEY,
    active_status      VARCHAR(1)     NOT NULL,
    curr_bal           NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    credit_limit       NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    cash_credit_limit  NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    open_date          VARCHAR(10),
    expiration_date    VARCHAR(10),
    reissue_date       VARCHAR(10),
    curr_cyc_credit    NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    curr_cyc_debit     NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    addr_zip           VARCHAR(10),
    group_id           VARCHAR(10)
);

-- CARDDAT (CVACT02Y.cpy, RECLN 150)
CREATE TABLE cards (
    card_num           VARCHAR(16)    PRIMARY KEY,
    acct_id            BIGINT         NOT NULL,
    cvv_cd             INTEGER        NOT NULL,
    embossed_name      VARCHAR(50),
    expiration_date    VARCHAR(10),
    active_status      VARCHAR(1)     NOT NULL
);
CREATE INDEX idx_cards_acct_id ON cards (acct_id);

-- CARDXREF (CVACT03Y.cpy, RECLN 50)
CREATE TABLE card_xref (
    card_num           VARCHAR(16)    PRIMARY KEY,
    cust_id            BIGINT         NOT NULL,
    acct_id            BIGINT         NOT NULL
);
CREATE INDEX idx_card_xref_acct_id ON card_xref (acct_id);
CREATE INDEX idx_card_xref_cust_id ON card_xref (cust_id);

-- CUSTDAT (CVCUS01Y.cpy, RECLN 500)
CREATE TABLE customers (
    cust_id            BIGINT         PRIMARY KEY,
    first_name         VARCHAR(25),
    middle_name        VARCHAR(25),
    last_name          VARCHAR(25),
    addr_line_1        VARCHAR(50),
    addr_line_2        VARCHAR(50),
    addr_line_3        VARCHAR(50),
    addr_state_cd      VARCHAR(2),
    addr_country_cd    VARCHAR(3),
    addr_zip           VARCHAR(10),
    phone_num_1        VARCHAR(15),
    phone_num_2        VARCHAR(15),
    ssn                BIGINT,
    govt_issued_id     VARCHAR(20),
    dob_yyyy_mm_dd     VARCHAR(10),
    eft_account_id     VARCHAR(10),
    pri_card_holder_ind VARCHAR(1),
    fico_credit_score  INTEGER
);

-- TRANSACT (CVTRA05Y.cpy, RECLN 350)
CREATE TABLE transactions (
    tran_id            VARCHAR(16)    PRIMARY KEY,
    tran_type_cd       VARCHAR(2)     NOT NULL,
    tran_cat_cd        INTEGER        NOT NULL,
    tran_source        VARCHAR(10),
    tran_desc          VARCHAR(100),
    tran_amt           NUMERIC(11, 2) NOT NULL DEFAULT 0.00,
    merchant_id        BIGINT,
    merchant_name      VARCHAR(50),
    merchant_city      VARCHAR(50),
    merchant_zip       VARCHAR(10),
    card_num           VARCHAR(16)    NOT NULL,
    orig_ts            VARCHAR(26),
    proc_ts            VARCHAR(26)
);
CREATE INDEX idx_transactions_card_num ON transactions (card_num);
CREATE INDEX idx_transactions_proc_ts ON transactions (proc_ts);

-- TCATBALF (CVTRA01Y.cpy, RECLN 50)
CREATE TABLE transaction_category_balances (
    acct_id            BIGINT         NOT NULL,
    type_cd            VARCHAR(2)     NOT NULL,
    cat_cd             INTEGER        NOT NULL,
    balance            NUMERIC(11, 2) NOT NULL DEFAULT 0.00,
    PRIMARY KEY (acct_id, type_cd, cat_cd)
);

-- DISCGRP (CVTRA02Y.cpy, RECLN 50)
CREATE TABLE disclosure_groups (
    acct_group_id      VARCHAR(10)    NOT NULL,
    tran_type_cd       VARCHAR(2)     NOT NULL,
    tran_cat_cd        INTEGER        NOT NULL,
    int_rate           NUMERIC(6, 2)  NOT NULL DEFAULT 0.00,
    PRIMARY KEY (acct_group_id, tran_type_cd, tran_cat_cd)
);

-- TRANTYPE (CVTRA03Y.cpy, RECLN 60)
CREATE TABLE transaction_types (
    tran_type          VARCHAR(2)     PRIMARY KEY,
    tran_type_desc     VARCHAR(50)
);

-- TRANCATG (CVTRA04Y.cpy, RECLN 60)
CREATE TABLE transaction_categories (
    tran_type_cd       VARCHAR(2)     NOT NULL,
    tran_cat_cd        INTEGER        NOT NULL,
    tran_cat_type_desc VARCHAR(50),
    PRIMARY KEY (tran_type_cd, tran_cat_cd)
);

-- USRSEC (CSUSR01Y.cpy, RECLN 80)
CREATE TABLE users (
    user_id            VARCHAR(8)     PRIMARY KEY,
    first_name         VARCHAR(20),
    last_name          VARCHAR(20),
    password           VARCHAR(64)    NOT NULL,
    user_type          VARCHAR(1)     NOT NULL
);

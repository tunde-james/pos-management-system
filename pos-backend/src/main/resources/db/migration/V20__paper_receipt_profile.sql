-- 0018 paper receipt profile: tendered cash, till numbers, tax flags, business identity.

ALTER TABLE orders
    ADD COLUMN cash_tendered_kobo BIGINT NULL;

ALTER TABLE till_sessions
    ADD COLUMN till_number VARCHAR(16) NULL;

ALTER TABLE till_sessions
    ADD CONSTRAINT uk_till_sessions_till_number UNIQUE
        (till_number);

CREATE TABLE till_sequences (
    id            INT          NOT NULL PRIMARY KEY,
    current_value BIGINT       NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL
);

INSERT INTO till_sequences (id, current_value,
                            created_at, updated_at)
VALUES (1, 0, NOW(6), NOW(6));

ALTER TABLE products
    ADD COLUMN tax_exempt BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE stores
    ADD COLUMN rc_number VARCHAR(32) NULL;

ALTER TABLE stores
    ADD COLUMN tin VARCHAR(64) NULL;
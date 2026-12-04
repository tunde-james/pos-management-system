-- 0018: freeze the line's tax treatment at sale time, like the frozen price.
ALTER TABLE order_lines
    ADD COLUMN tax_exempt BOOLEAN NOT NULL DEFAULT FALSE;
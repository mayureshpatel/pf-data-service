-- pf-916: budgets are soft-deleted (deleted_at), but v18's unique (user_id, category_id, month, year)
-- also covered removed rows, so once a budget was removed a new one for the same category and month
-- failed on the key. the key now holds only among live rows: one live budget per user, category,
-- month and year, with any number of removed ones kept beside it.
--
-- no data changes: every existing row already satisfies the narrower rule. the constraint is dropped
-- by its generated name without if exists, so a name mismatch fails the migration instead of
-- silently leaving the old key in place.
ALTER TABLE budgets DROP CONSTRAINT budgets_user_id_category_id_month_year_key;

CREATE UNIQUE INDEX uq_budgets_user_category_month_year_live
    ON budgets (user_id, category_id, month, year)
    WHERE deleted_at IS NULL;

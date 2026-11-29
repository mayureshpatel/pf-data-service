-- pf-1003: the merchant list now orders by name and then id, since names aren't unique per user
-- and a name-only order let a tied merchant land on two pages or none. idx_merchants_user_id_name
-- (v42) only sorts by name, so a deep page added an incremental sort over the user's whole
-- merchant set: on a 10k-merchant user the last page went from ~3.1 ms to ~4.5 ms. with id in the
-- index the page walks it in the full order again (~3.2 ms).
--
-- the new index serves every lookup the old one did (same user_id, name prefix), so the old one
-- is dropped rather than kept as a second b-tree to update on every merchant write.
CREATE INDEX idx_merchants_user_id_name_id ON merchants (user_id, name, id);
DROP INDEX IF EXISTS idx_merchants_user_id_name;

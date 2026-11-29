-- pf-998: the merchant list's similar-names column (merchantqueries.list_rows_open) compares
-- lower(btrim(name)) across all of a user's merchants for every listed row. with only
-- (user_id) and (user_id, name) to go on, each row scanned every one of the user's merchants:
-- on a seeded 10k-merchant user a 50-row page took ~400 ms and the similar-names filter's count
-- ~80 s.
--
-- text_pattern_ops lets one index serve both lookups the query makes: equality against the
-- name and its whole-word prefixes, and the ~>=~ / ~<~ byte range that finds longer names
-- starting with "<name> ". with it the same page takes ~3 ms and the count ~175 ms.
CREATE INDEX idx_merchants_user_id_normalized_name
    ON merchants (user_id, lower(btrim(name)) text_pattern_ops);

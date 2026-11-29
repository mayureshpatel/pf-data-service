-- pf-1001: idx_merchants_user_id (v29) is a strict prefix of idx_merchants_user_id_name (v42)
-- and idx_merchants_user_id_normalized_name (v49), so every lookup it served by user alone is
-- served as well by one of those: on a 120k-merchant table (one 10k-merchant user, 500 users of
-- 200) find-all-by-user, the list's count and the user-delete cascade all moved to the v49
-- index at the same cost. dropping it saves a third b-tree update on every merchant write.
--
-- idx_merchants_user_id_name stays: the list's name-ordered page walks it instead of sorting
-- the user's whole merchant set.
DROP INDEX IF EXISTS idx_merchants_user_id;

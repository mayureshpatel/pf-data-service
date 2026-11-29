package com.mayureshpatel.pfdataservice.repository.merchant.query;

import lombok.NoArgsConstructor;

/**
 * SQL query constants for {@code MerchantRepository}. The {@code representative_merchant_id}/
 * {@code display_name} column aliases in {@link #FIND_MERCHANT_TOTALS}
 * predate PF-845 (when merchant identities could still
 * fragment into clusters needing a "representative" one); kept as-is post-PF-845 to avoid
 * breaking the frontend wire contract, even though every merchant is now its own representative.
 */
@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class MerchantQueries {

    // language=SQL
    public static final String FIND_BY_ID = """
            select *
            from merchants
            where id = :id
            """;

    // language=SQL
    public static final String FIND_ALL_BY_USER_ID = """
            select *
            from merchants
            where user_id = :userId
            """;

    /**
     * The merchant list's columns (PF-320, PF-986), read from a source the caller aliases
     * {@code merchants}: all its columns, with how many description links, rules and live transactions point at it,
     * and up to three of the user's other merchants whose names it shares as a whole-word prefix
     * ("kroger" and "kroger fuel center"), or matches outright. Shared by {@link #LIST_ROWS_OPEN}
     * and {@link #LIST_PAGE_OPEN}, so the filtered and unfiltered lists compute them the same way.
     *
     * <p>The similar names come from two disjoint probes of
     * {@code idx_merchants_user_id_normalized_name} (V49, PF-998) rather than one {@code or},
     * which kept the planner from using any index: other names equal to this one or to one of its
     * whole-word prefixes, then other names inside the byte range that starts with this name plus
     * a space (space is {@code 0x20}, so {@code '!'} closes it). The prefix range is written out
     * because {@code starts_with} only becomes an index range for a constant prefix.
     */
    // language=SQL
    private static final String LIST_COLUMNS = """
                       merchants.*,
                       (select count(*) from merchant_description_links links
                        where links.merchant_id = merchants.id) as link_count,
                       (select count(*) from merchant_rules rules
                        where rules.merchant_id = merchants.id) as rule_count,
                       (select count(*) from transactions t
                        where t.merchant_id = merchants.id and t.deleted_at is null) as transaction_count,
                       array(select near.name
                             from (select other.name
                                   from merchants other
                                   where other.user_id = merchants.user_id
                                     and other.id <> merchants.id
                                     and lower(btrim(other.name)) = any(
                                             array[lower(btrim(merchants.name))]
                                             -- the space after the slice colon keeps spring from reading ":i" as a parameter
                                             || array(select array_to_string(words[1 : i], ' ')
                                                      from (select string_to_array(lower(btrim(merchants.name)), ' ') as words) split,
                                                           generate_series(1, cardinality(words) - 1) i))
                                   union all
                                   select other.name
                                   from merchants other
                                   where other.user_id = merchants.user_id
                                     and lower(btrim(other.name)) ~>=~ (lower(btrim(merchants.name)) || ' ')
                                     and lower(btrim(other.name)) ~<~ (lower(btrim(merchants.name)) || '!')) near
                             order by lower(near.name)
                             limit 3) as similar_names
            """;

    /**
     * The merchant list's rows before paging, for a list filtered on a computed column (PF-986):
     * each of the user's merchants with {@link #LIST_COLUMNS}. The caller closes the subquery
     * after appending {@link #LIST_SEARCH_CLAUSE} when searching, then filters on the computed
     * columns, so the filter and the count see the same rows. Every candidate row needs its
     * computed columns here, since the filter reads them.
     */
    public static final String LIST_ROWS_OPEN = "select * from (select " + LIST_COLUMNS
            + " from merchants where user_id = :userId ";

    /** Narrows {@link #LIST_ROWS_OPEN} to a case-insensitive name or city substring. */
    // language=SQL
    public static final String LIST_SEARCH_CLAUSE = """
                  and (name ilike :search or city ilike :search)
            """;

    /** Closes {@link #LIST_ROWS_OPEN}; a filter condition on the computed columns follows. */
    public static final String LIST_ROWS_CLOSE = ") listed where ";

    /**
     * Opens an unfiltered list page (PF-1002). The caller appends {@link #LIST_SEARCH_CLAUSE}
     * when searching, then the name order and the limit/offset, then {@link #LIST_PAGE_CLOSE} and
     * the name order again. The page's merchants are picked from {@code merchants} alone, so
     * {@link #LIST_COLUMNS} runs only for the rows returned: postgres evaluates a select list for
     * every row an {@code offset} skips, which put the last page of a 10k-merchant list near
     * 350 ms when the columns were computed before paging.
     */
    public static final String LIST_PAGE_OPEN = "select " + LIST_COLUMNS
            + " from (select * from merchants where user_id = :userId ";

    /** Closes {@link #LIST_PAGE_OPEN}'s page of merchants; the name order follows. */
    public static final String LIST_PAGE_CLOSE = ") merchants";

    // language=SQL
    public static final String FIND_BY_IDS_AND_USER_ID = """
            select *
            from merchants
            where id in (:ids)
              and user_id = :userId
            """;

    // language=SQL
    public static final String FIND_BY_ID_AND_USER_ID = """
            select *
            from merchants
            where id = :id
              and user_id = :userId
            """;

    // language=SQL -- PF-845: merchants are deliberately user-owned and can no longer fragment, so
    // grouping goes back to the merchant's own id/name directly. Column aliases kept as
    // representative_merchant_id/display_name (not renamed to merchant_id/name) so the wire
    // contract stays stable for the frontend until PF-847 touches it -- see MerchantBreakdownDto's
    // own Javadoc.
    public static final String FIND_MERCHANT_TOTALS = """
            select m.id as representative_merchant_id,
                   m.name as display_name,
                   sum(t.amount) as total,
                   count(*) as transaction_count
            from transactions t
            join accounts a on t.account_id = a.id
            join merchants m on t.merchant_id = m.id
            where a.user_id = :userId
              and t.date >= :startDate
              and t.date < :endDate
              and t.type = 'EXPENSE'
              and t.deleted_at is null
            group by m.id, m.name
            """;

    // language=SQL
    public static final String INSERT = """
            insert into merchants (user_id, name, city, state, postal_code, country)
            values (:userId, :name, :city, :state, :postalCode, :country)
            returning id
            """;

    // language=SQL
    public static final String UPDATE = """
            update merchants
            set name = :name,
                city = :city,
                state = :state,
                postal_code = :postalCode,
                country = :country,
                updated_at = CURRENT_TIMESTAMP
            where id = :id
              and user_id = :userId
            """;

    // language=SQL
    public static final String DELETE = """
            delete from merchants
            where id = :id
              and user_id = :userId
            """;
}

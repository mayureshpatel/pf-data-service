package com.mayureshpatel.pfdataservice.repository.merchant.query;

import lombok.NoArgsConstructor;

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

    public static final String LIST_ROWS_OPEN = "select * from (select " + LIST_COLUMNS
            + " from merchants where user_id = :userId ";

    // language=SQL
    public static final String LIST_SEARCH_CLAUSE = """
                  and (name ilike :search or city ilike :search)
            """;

    public static final String LIST_ROWS_CLOSE = ") listed where ";

    public static final String LIST_PAGE_OPEN = "select " + LIST_COLUMNS
            + " from (select * from merchants where user_id = :userId ";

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
    public static final String FIND_MERCHANT_TOTALS = """
            select m.id as representative_merchant_id,
                   m.name as display_name,
                   sum(case when t.type = 'REFUND' then -t.amount else t.amount end) as total,
                   count(*) as transaction_count
            from transactions t
            join accounts a on t.account_id = a.id
            join merchants m on t.merchant_id = m.id
            where a.user_id = :userId
              and t.date >= :startDate
              and t.date < :endDate
              and t.type in ('EXPENSE', 'REFUND')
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

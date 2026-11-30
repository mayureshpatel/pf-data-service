package com.mayureshpatel.pfdataservice.repository.merchant.query;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class MerchantRuleQueries {

    // language=SQL
    public static final String FIND_ALL_BY_USER_ID = """
                select mr.*,
                       m.name as merchant_name,
                       m.city as merchant_city,
                       m.state as merchant_state,
                       m.postal_code as merchant_postal_code,
                       m.country as merchant_country
                from merchant_rules mr
                    left join merchants m on mr.merchant_id = m.id
                where mr.user_id = :userId
                order by mr.priority desc,
                         (select coalesce(sum(length(mrk.keyword)), 0)
                          from merchant_rule_keywords mrk
                          where mrk.rule_id = mr.id) desc,
                         mr.id asc
            """;

    // language=SQL
    public static final String FIND_BY_ID = """
                select mr.*,
                       m.name as merchant_name,
                       m.city as merchant_city,
                       m.state as merchant_state,
                       m.postal_code as merchant_postal_code,
                       m.country as merchant_country
                from merchant_rules mr
                    left join merchants m on mr.merchant_id = m.id
                where mr.id = :id
            """;

    // language=SQL
    public static final String FIND_KEYWORDS_BY_USER_ID = """
            select mrk.rule_id, mrk.keyword
            from merchant_rule_keywords mrk
                join merchant_rules mr on mrk.rule_id = mr.id
            where mr.user_id = :userId
            order by mrk.rule_id, mrk.id
            """;

    // language=SQL
    public static final String FIND_KEYWORDS_BY_RULE_ID = """
            select keyword
            from merchant_rule_keywords
            where rule_id = :ruleId
            order by id
            """;

    // language=SQL
    public static final String INSERT = """
                insert into merchant_rules (merchant_id, priority, min_amount, max_amount, match_type, user_id, created_at, updated_at)
                values (:merchantId, :priority, :minAmount, :maxAmount, :matchType, :userId, current_timestamp, current_timestamp)
                returning id
            """;

    // language=SQL
    public static final String INSERT_KEYWORD = """
            insert into merchant_rule_keywords (rule_id, keyword)
            values (:ruleId, :keyword)
            """;

    // language=SQL
    public static final String DELETE_KEYWORDS_BY_RULE_ID = """
            delete from merchant_rule_keywords where rule_id = :ruleId
            """;

    // language=SQL
    public static final String UPDATE = """
            update merchant_rules
            set merchant_id = :merchantId,
                priority = :priority,
                min_amount = :minAmount,
                max_amount = :maxAmount,
                match_type = :matchType,
                updated_at = CURRENT_TIMESTAMP
            where id = :id
              and user_id = :userId
            """;

    // language=SQL
    public static final String DELETE = """
            delete from merchant_rules where id = :id and user_id = :userId
            """;
}

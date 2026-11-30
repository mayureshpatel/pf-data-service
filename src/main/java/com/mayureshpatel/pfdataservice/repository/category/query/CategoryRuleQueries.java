package com.mayureshpatel.pfdataservice.repository.category.query;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class CategoryRuleQueries {

    // language=SQL
    public static final String FIND_ALL_BY_USER_ID = """
                select cr.*,
                       c.name as category_name,
                       c.color as category_color,
                       c.icon as category_icon,
                       c.type as category_type
                from category_rules cr
                    left join categories c on cr.category_id = c.id
                where cr.user_id = :userId
                order by cr.priority desc,
                         (select coalesce(sum(length(crk.keyword)), 0)
                          from category_rule_keywords crk
                          where crk.rule_id = cr.id) desc,
                         cr.id asc
            """;

    // language=SQL
    public static final String FIND_BY_ID = """
                select cr.*,
                       c.name as category_name,
                       c.color as category_color,
                       c.icon as category_icon,
                       c.type as category_type
                from category_rules cr
                    left join categories c on cr.category_id = c.id
                where cr.id = :id
            """;

    // language=SQL
    public static final String FIND_KEYWORDS_BY_USER_ID = """
            select crk.rule_id, crk.keyword
            from category_rule_keywords crk
                join category_rules cr on crk.rule_id = cr.id
            where cr.user_id = :userId
            order by crk.rule_id, crk.id
            """;

    // language=SQL
    public static final String FIND_KEYWORDS_BY_RULE_ID = """
            select keyword
            from category_rule_keywords
            where rule_id = :ruleId
            order by id
            """;

    // language=SQL
    public static final String INSERT = """
                insert into category_rules (category_id, priority, min_amount, max_amount, match_type, user_id, created_at, updated_at)
                values (:categoryId, :priority, :minAmount, :maxAmount, :matchType, :userId, current_timestamp, current_timestamp)
                returning id
            """;

    // language=SQL
    public static final String INSERT_KEYWORD = """
            insert into category_rule_keywords (rule_id, keyword)
            values (:ruleId, :keyword)
            """;

    // language=SQL
    public static final String DELETE_KEYWORDS_BY_RULE_ID = """
            delete from category_rule_keywords where rule_id = :ruleId
            """;

    // language=SQL
    public static final String UPDATE = """
            update category_rules
            set category_id = :categoryId,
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
            delete from category_rules where id = :id and user_id = :userId
            """;

    // language=SQL
    public static final String COUNT_BY_CATEGORY_ID = """
            select count(*)
            from category_rules
            where category_id = :categoryId
            """;
}

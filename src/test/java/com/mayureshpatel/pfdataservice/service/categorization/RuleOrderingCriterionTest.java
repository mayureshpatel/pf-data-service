package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RuleOrdering deciding criterion")
class RuleOrderingCriterionTest {

    private static MerchantRule rule(long id, Integer priority, String... keywords) {
        return MerchantRule.builder().id(id).priority(priority).matchType(MatchType.OR).keywords(List.of(keywords)).build();
    }

    @Test
    @DisplayName("should name priority when priorities differ, even with longer keywords behind")
    void shouldNamePriority() {
        MerchantRule ahead = rule(9L, 5, "a");
        MerchantRule behind = rule(1L, 0, "much longer keyword");

        RuleOrdering.Criterion criterion = RuleOrdering.decidingCriterion(ahead, behind);

        assertThat(criterion).isEqualTo(RuleOrdering.Criterion.PRIORITY);
        assertThat(RuleOrdering.compare(ahead, behind)).isNegative();
    }

    @Test
    @DisplayName("should name keyword length on a priority tie, and id on a full tie")
    void shouldNameKeywordLengthThenId() {
        MerchantRule longer = rule(9L, 0, "kroger fuel");
        MerchantRule shorter = rule(1L, 0, "kroger");
        MerchantRule twin = rule(2L, 0, "KROGER");

        RuleOrdering.Criterion byLength = RuleOrdering.decidingCriterion(longer, shorter);
        RuleOrdering.Criterion byId = RuleOrdering.decidingCriterion(shorter, twin);

        assertThat(byLength).isEqualTo(RuleOrdering.Criterion.KEYWORD_LENGTH);
        assertThat(byId).isEqualTo(RuleOrdering.Criterion.ID);
        assertThat(RuleOrdering.compare(shorter, twin)).isNegative();
    }

    @Test
    @DisplayName("should treat a null priority as different from zero")
    void shouldSeparateNullPriority() {
        MerchantRule nullPriority = rule(9L, null, "a");
        MerchantRule zero = rule(1L, 0, "a");

        RuleOrdering.Criterion criterion = RuleOrdering.decidingCriterion(nullPriority, zero);

        assertThat(criterion).isEqualTo(RuleOrdering.Criterion.PRIORITY);
    }
}

package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionAmountDto;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MerchantRuleMatchCounter Unit Tests")
class MerchantRuleMatchCounterTest {

    private static final String SHELL_DESCRIPTION = "SHELL 1";

    private final MerchantRuleMatchCounter counter = new MerchantRuleMatchCounter(new RuleMatcher());

    private static DescriptionAmountDto row(String description, String amount) {
        return new DescriptionAmountDto(description, new BigDecimal(amount));
    }

    private static MerchantRule rule(long id, BigDecimal min, BigDecimal max, String... keywords) {
        return MerchantRule.builder().id(id).priority(0).matchType(MatchType.OR)
                .keywords(List.of(keywords)).minAmount(min).maxAmount(max).build();
    }

    @Test
    @DisplayName("should count transactions and distinct folded descriptions, whether or not the rule wins")
    void shouldCountMatches() {
        List<DescriptionAmountDto> rows = List.of(
                row("KROGER #1", "-10.00"),
                row("kroger #1", "-12.00"),
                row("KROGER #2", "-5.00"),
                row("KROGER FUEL #3", "-40.00"),
                row("PUBLIX", "-9.00"));
        MerchantRule kroger = rule(1L, null, null, "kroger");
        MerchantRule fuel = rule(2L, null, null, "kroger fuel");

        Map<Long, MerchantRuleMatchCounter.Counts> counts = counter.count(List.of(kroger, fuel), rows);

        assertThat(counts.get(1L)).isEqualTo(new MerchantRuleMatchCounter.Counts(3, 4));
        assertThat(counts.get(2L)).isEqualTo(new MerchantRuleMatchCounter.Counts(1, 1));
    }

    @Test
    @DisplayName("should apply the amount range to the absolute amount and give unmatched rules zero")
    void shouldApplyAmountRange() {
        List<DescriptionAmountDto> rows = List.of(row("SHELL 1", "-30.00"), row("SHELL 2", "-80.00"));
        MerchantRule small = rule(1L, BigDecimal.TEN, new BigDecimal("50"), "shell");
        MerchantRule none = rule(2L, null, null, "chevron");

        Map<Long, MerchantRuleMatchCounter.Counts> counts = counter.count(List.of(small, none), rows);

        assertThat(counts.get(1L)).isEqualTo(new MerchantRuleMatchCounter.Counts(1, 1));
        assertThat(counts.get(2L)).isEqualTo(new MerchantRuleMatchCounter.Counts(0, 0));
    }

    @Test
    @DisplayName("should apply the amount range per row when rows share one description")
    void shouldApplyAmountRangeToRowsSharingDescription() {
        List<DescriptionAmountDto> rows = List.of(
                row(SHELL_DESCRIPTION, "-30.00"),
                row(SHELL_DESCRIPTION, "-80.00"),
                row(SHELL_DESCRIPTION, "-45.00"),
                row("SHELL 2", "-90.00"));
        MerchantRule small = rule(1L, BigDecimal.TEN, new BigDecimal("50"), "shell");
        MerchantRule open = rule(2L, null, null, "shell");

        Map<Long, MerchantRuleMatchCounter.Counts> counts = counter.count(List.of(small, open), rows);

        assertThat(counts.get(1L)).isEqualTo(new MerchantRuleMatchCounter.Counts(1, 2));
        assertThat(counts.get(2L)).isEqualTo(new MerchantRuleMatchCounter.Counts(2, 4));
    }

    @Test
    @DisplayName("should count 250 rules over 1,000 descriptions and 20,000 transactions")
    void shouldCountLargeLedger() {
        List<MerchantRule> rules = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            rules.add(rule(i, null, null, "merchant" + i + " "));
        }
        List<DescriptionAmountDto> rows = new ArrayList<>();
        for (int i = 0; i < 20_000; i++) {
            int description = i % 1_000;
            rows.add(row("MERCHANT" + (description % 300) + " STORE " + description + " ROSWELL GA", "-" + (i % 200 + 1) + ".00"));
        }

        Map<Long, MerchantRuleMatchCounter.Counts> counts = counter.count(rules, rows);

        assertThat(counts).hasSize(250);
        assertThat(counts.get(7L)).isEqualTo(new MerchantRuleMatchCounter.Counts(4, 80));
        assertThat(counts.get(249L)).isEqualTo(new MerchantRuleMatchCounter.Counts(3, 60));
    }
}

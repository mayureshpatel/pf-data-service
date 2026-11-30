package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("RuleMatcher Unit Tests")
class RuleMatcherTest {

    private static final String DESCRIPTION = "AMAZON MARKETPLACE PURCHASE";
    private static final String KEYWORD_AMAZON = "amazon";
    private static final String MAX_AMOUNT = "20.00";
    private static final String MIN_AMOUNT = "5.00";

    private final RuleMatcher matcher = new RuleMatcher();

    @Test
    @DisplayName("matches_orRule_anyKeywordCaseInsensitive")
    void matches_orRule_anyKeywordCaseInsensitive() {
        CategoryRule rule = CategoryRule.builder().keywords(List.of("netflix", KEYWORD_AMAZON)).matchType(MatchType.OR).build();

        boolean result = matcher.matches(DESCRIPTION, null, rule);

        assertTrue(result);
    }

    @Test
    @DisplayName("matches_andRule_requiresAllKeywords")
    void matches_andRule_requiresAllKeywords() {
        CategoryRule both = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON, "purchase")).matchType(MatchType.AND).build();
        CategoryRule oneMissing = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON, "netflix")).matchType(MatchType.AND).build();

        boolean bothResult = matcher.matches(DESCRIPTION, null, both);
        boolean missingResult = matcher.matches(DESCRIPTION, null, oneMissing);

        assertTrue(bothResult);
        assertFalse(missingResult);
    }

    @Test
    @DisplayName("matches_noKeywords_neverMatches")
    void matches_noKeywords_neverMatches() {
        CategoryRule empty = CategoryRule.builder().keywords(List.of()).matchType(MatchType.AND).build();
        CategoryRule nullKeywords = CategoryRule.builder().keywords(null).matchType(MatchType.OR).build();

        boolean emptyResult = matcher.matches(DESCRIPTION, null, empty);
        boolean nullResult = matcher.matches(DESCRIPTION, null, nullKeywords);

        assertFalse(emptyResult);
        assertFalse(nullResult);
    }

    @Test
    @DisplayName("matches_amountRange_usesAbsoluteMagnitudeInclusive")
    void matches_amountRange_usesAbsoluteMagnitudeInclusive() {
        CategoryRule rule = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON)).matchType(MatchType.OR)
                .minAmount(new BigDecimal(MIN_AMOUNT)).maxAmount(new BigDecimal(MAX_AMOUNT)).build();

        assertTrue(matcher.matches(DESCRIPTION, new BigDecimal("-20.00"), rule));
        assertFalse(matcher.matches(DESCRIPTION, new BigDecimal("-20.01"), rule));
        assertTrue(matcher.matches(DESCRIPTION, new BigDecimal("-5.00"), rule));
        assertFalse(matcher.matches(DESCRIPTION, new BigDecimal("-4.99"), rule));
    }

    @Test
    @DisplayName("matches_rangeSetButNullAmount_false")
    void matches_rangeSetButNullAmount_false() {
        CategoryRule rule = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON)).matchType(MatchType.OR)
                .maxAmount(new BigDecimal(MAX_AMOUNT)).build();

        boolean result = matcher.matches(DESCRIPTION, null, rule);

        assertFalse(result);
    }

    @Test
    @DisplayName("matches_noRange_keywordAloneSuffices")
    void matches_noRange_keywordAloneSuffices() {
        CategoryRule rule = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON)).matchType(MatchType.OR).build();

        boolean result = matcher.matches(DESCRIPTION, new BigDecimal("-9999.00"), rule);

        assertTrue(result);
    }

    @Test
    @DisplayName("matches_nullDescription_false")
    void matches_nullDescription_false() {
        CategoryRule rule = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON)).matchType(MatchType.OR).build();

        boolean result = matcher.matches(null, new BigDecimal("1.00"), rule);

        assertFalse(result);
    }
}

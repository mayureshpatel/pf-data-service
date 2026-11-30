package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("RuleBasedCategorizationStrategy Unit Tests")
class RuleBasedCategorizationStrategyTest {

    private static final String KEYWORD_AMAZON = "Amazon";
    private static final String MAX_AMOUNT = "20.00";
    private static final String MIN_AMOUNT = "5.00";

    private final RuleBasedCategorizationStrategy strategy = new RuleBasedCategorizationStrategy(new RuleMatcher());

    @Nested
    @DisplayName("categorize (Domain)")
    class CategorizeDomainTests {
        @Test
        @DisplayName("should return category ID if keyword matches description case-insensitively")
        void shouldMatchKeyword() {
            Transaction t = Transaction.builder().description("AMAZON MARKETPLACE").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(10L).build())
                    .build();

            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isPresent());
            assertEquals(10L, result.get());
        }

        @Test
        @DisplayName("should return empty if no rules match")
        void shouldNotMatch() {
            Transaction t = Transaction.builder().description("Unknown").build();
            CategoryRule rule = CategoryRule.builder().keywords(List.of(KEYWORD_AMAZON)).build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("should return empty if description or rules are missing")
        void shouldHandleNulls() {
            assertTrue(strategy.categorize(Transaction.builder().description(null).build(), CategorizationStrategy.CategorizationContext.builder().rules(List.of()).build()).isEmpty());
            assertTrue(strategy.categorize(Transaction.builder().description("Test").build(), CategorizationStrategy.CategorizationContext.builder().rules(null).build()).isEmpty());
        }

        @Test
        @DisplayName("should handle empty rules list")
        void shouldHandleEmptyRules() {
            Optional<Long> result = strategy.categorize(Transaction.builder().description("Test").build(),
                    CategorizationStrategy.CategorizationContext.builder().rules(List.of()).build());

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("PF-313: when two rules both match, the FIRST one in the rules list wins -- this "
                + "strategy trusts list order as priority order rather than re-sorting itself, since "
                + "CategoryRuleQueries.FIND_ALL_BY_USER_ID already delivers rules in priority order")
        void shouldTakeFirstMatchingRuleWhenMultipleMatch() {
            Transaction t = Transaction.builder().description("WHOLEFDS #1234").build();
            CategoryRule higherPriorityRule = CategoryRule.builder()
                    .keywords(List.of("WHOLEFDS"))
                    .category(Category.builder().id(7L).build())
                    .priority(10)
                    .build();
            CategoryRule lowerPriorityRule = CategoryRule.builder()
                    .keywords(List.of("FDS"))
                    .category(Category.builder().id(99L).build())
                    .priority(1)
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(higherPriorityRule, lowerPriorityRule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isPresent());
            assertEquals(7L, result.get());
        }

        @Test
        @DisplayName("PF-313: genuinely list-order-dependent, not coincidence -- reversing the same "
                + "two rules flips which category wins")
        void shouldFollowListOrderNotSomeOtherImplicitRule() {
            Transaction t = Transaction.builder().description("WHOLEFDS #1234").build();
            CategoryRule higherPriorityRule = CategoryRule.builder()
                    .keywords(List.of("WHOLEFDS"))
                    .category(Category.builder().id(7L).build())
                    .priority(10)
                    .build();
            CategoryRule lowerPriorityRule = CategoryRule.builder()
                    .keywords(List.of("FDS"))
                    .category(Category.builder().id(99L).build())
                    .priority(1)
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(lowerPriorityRule, higherPriorityRule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isPresent());
            assertEquals(99L, result.get());
        }

        @Test
        @DisplayName("PF-314: the ticket's own worked example -- \"Amazon\" under $20 goes to "
                + "Household, over $100 goes to Electronics")
        void shouldPickTheRangeThatMatchesTheTransactionAmount() {
            CategoryRule underTwenty = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(1L).build())
                    .priority(0)
                    .maxAmount(new java.math.BigDecimal(MAX_AMOUNT))
                    .build();
            CategoryRule overOneHundred = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(2L).build())
                    .priority(0)
                    .minAmount(new java.math.BigDecimal("100.00"))
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(underTwenty, overOneHundred))
                    .build();

            Optional<Long> cheapResult = strategy.categorize(
                    Transaction.builder().description("AMAZON MKTP").amount(new java.math.BigDecimal("15.00")).build(), context);
            Optional<Long> expensiveResult = strategy.categorize(
                    Transaction.builder().description("AMAZON MKTP").amount(new java.math.BigDecimal("150.00")).build(), context);
            Optional<Long> midRangeResult = strategy.categorize(
                    Transaction.builder().description("AMAZON MKTP").amount(new java.math.BigDecimal("50.00")).build(), context);

            assertEquals(1L, cheapResult.orElseThrow());
            assertEquals(2L, expensiveResult.orElseThrow());
            assertTrue(midRangeResult.isEmpty(), "an amount matching neither range should not match either rule");
        }

        @Test
        @DisplayName("PF-314: should match when the amount falls exactly on the min boundary "
                + "(inclusive)")
        void shouldMatchAtMinBoundaryInclusive() {
            Transaction t = Transaction.builder().description(KEYWORD_AMAZON).amount(new java.math.BigDecimal(MIN_AMOUNT)).build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(10L).build())
                    .minAmount(new java.math.BigDecimal(MIN_AMOUNT))
                    .maxAmount(new java.math.BigDecimal(MAX_AMOUNT))
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertEquals(10L, result.orElseThrow());
        }

        @Test
        @DisplayName("PF-314: should match when the amount falls exactly on the max boundary "
                + "(inclusive)")
        void shouldMatchAtMaxBoundaryInclusive() {
            Transaction t = Transaction.builder().description(KEYWORD_AMAZON).amount(new java.math.BigDecimal(MAX_AMOUNT)).build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(10L).build())
                    .minAmount(new java.math.BigDecimal(MIN_AMOUNT))
                    .maxAmount(new java.math.BigDecimal(MAX_AMOUNT))
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertEquals(10L, result.orElseThrow());
        }

        @Test
        @DisplayName("PF-314: keyword match alone remains sufficient when a rule has no range set")
        void shouldMatchOnKeywordAloneWhenNoRangeSet() {
            Transaction t = Transaction.builder().description(KEYWORD_AMAZON).amount(new java.math.BigDecimal("99999.00")).build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(10L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertEquals(10L, result.orElseThrow());
        }

        @Test
        @DisplayName("PF-314: a rule with a range set should not match when the transaction's amount "
                + "is unknown (null) -- there's nothing to compare the range against")
        void shouldNotMatchRangeRuleWhenTransactionAmountIsNull() {
            Transaction t = Transaction.builder().description(KEYWORD_AMAZON).amount(null).build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(10L).build())
                    .minAmount(new java.math.BigDecimal(MIN_AMOUNT))
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("PF-315: AND rule only matches when every keyword is present")
        void shouldMatchAndRuleWhenAllKeywordsPresent() {
            Transaction t = Transaction.builder().description("AMZN MKTP US").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of("AMZN", "MKTP"))
                    .matchType(MatchType.AND)
                    .category(Category.builder().id(10L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertEquals(10L, result.orElseThrow());
        }

        @Test
        @DisplayName("PF-315: AND rule does not match when only some keywords are present")
        void shouldNotMatchAndRuleWhenOnlySomeKeywordsPresent() {
            Transaction t = Transaction.builder().description("AMZN DIGITAL").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of("AMZN", "MKTP"))
                    .matchType(MatchType.AND)
                    .category(Category.builder().id(10L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("PF-315: OR rule matches when at least one keyword is present")
        void shouldMatchOrRuleWhenAtLeastOneKeywordPresent() {
            Transaction t = Transaction.builder().description("UBER TRIP 123").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of("UBER", "LYFT"))
                    .matchType(MatchType.OR)
                    .category(Category.builder().id(10L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertEquals(10L, result.orElseThrow());
        }

        @Test
        @DisplayName("PF-315: OR rule does not match when none of the keywords are present")
        void shouldNotMatchOrRuleWhenNoKeywordsPresent() {
            Transaction t = Transaction.builder().description("TAXI RECEIPT").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of("UBER", "LYFT"))
                    .matchType(MatchType.OR)
                    .category(Category.builder().id(10L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("PF-315: a rule with an empty keyword list never matches -- not left to AND's "
                + "vacuous truth on an empty stream, which would otherwise match every transaction")
        void shouldNeverMatchEmptyKeywordList() {
            Transaction t = Transaction.builder().description("ANYTHING AT ALL").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of())
                    .matchType(MatchType.AND)
                    .category(Category.builder().id(10L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(t, context);

            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("categorize (Request)")
    class CategorizeRequestTests {
        @Test
        @DisplayName("should match keyword for update request")
        void shouldMatchRequest() {
            TransactionUpdateRequest req = TransactionUpdateRequest.builder().description("Netflix.com").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of("Netflix"))
                    .category(Category.builder().id(20L).build())
                    .build();

            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(req, context);

            assertTrue(result.isPresent());
            assertEquals(20L, result.get());
        }

        @Test
        @DisplayName("should return empty if description or rules are missing for request")
        void shouldHandleNullsInRequest() {
            assertTrue(strategy.categorize(TransactionUpdateRequest.builder().description(null).build(), CategorizationStrategy.CategorizationContext.builder().rules(List.of()).build()).isEmpty());
            assertTrue(strategy.categorize(TransactionUpdateRequest.builder().description("Test").build(), CategorizationStrategy.CategorizationContext.builder().rules(null).build()).isEmpty());
        }

        @Test
        @DisplayName("PF-314: amount-range check also applies to the edited-transaction (request) path")
        void shouldRespectAmountRangeForRequest() {
            TransactionUpdateRequest req = TransactionUpdateRequest.builder()
                    .description(KEYWORD_AMAZON)
                    .amount(new java.math.BigDecimal("500.00"))
                    .build();
            CategoryRule tooNarrow = CategoryRule.builder()
                    .keywords(List.of(KEYWORD_AMAZON))
                    .category(Category.builder().id(20L).build())
                    .maxAmount(new java.math.BigDecimal(MAX_AMOUNT))
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(tooNarrow))
                    .build();

            Optional<Long> result = strategy.categorize(req, context);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("PF-315: AND/OR matching also applies to the edited-transaction (request) path")
        void shouldRespectMatchTypeForRequest() {
            TransactionUpdateRequest req = TransactionUpdateRequest.builder().description("AMZN DIGITAL").build();
            CategoryRule rule = CategoryRule.builder()
                    .keywords(List.of("AMZN", "MKTP"))
                    .matchType(MatchType.AND)
                    .category(Category.builder().id(20L).build())
                    .build();
            CategorizationStrategy.CategorizationContext context = CategorizationStrategy.CategorizationContext.builder()
                    .rules(List.of(rule))
                    .build();

            Optional<Long> result = strategy.categorize(req, context);

            assertTrue(result.isEmpty());
        }
    }

    @Test
    void shouldReturnOrder() {
        assertEquals(100, strategy.getOrder());
    }
}

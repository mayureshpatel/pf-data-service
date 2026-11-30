package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapOutcome;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapReason;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("MerchantRuleOverlapFinder Unit Tests")
class MerchantRuleOverlapFinderTest {

    private static final Merchant TARGET = Merchant.builder().id(10L).name("Kroger").build();
    private static final Merchant OTHER = Merchant.builder().id(20L).name("Kroger Fuel").build();
    private static final Merchant THIRD = Merchant.builder().id(30L).name("Shell").build();
    private static final String KROGER = "kroger";
    private static final String KROGER_FUEL = "kroger fuel";
    private static final String KROGER_STORE = "KROGER #123";
    private static final String KROGER_FUEL_STORE = "KROGER FUEL #7";
    private static final int LIMIT = MerchantRuleOverlapDto.MAX_DESCRIPTIONS;
    private static final Long PREVIEWED_ID = 1L;
    private static final Long OTHER_RULE_ID = 2L;

    @Mock
    private MerchantService merchantService;
    @Mock
    private MerchantRuleRepository merchantRuleRepository;

    private MerchantRuleOverlapFinder finder;
    private long nextTransactionId;

    @BeforeEach
    void setUp() {
        RuleMatcher ruleMatcher = new RuleMatcher();
        finder = new MerchantRuleOverlapFinder(ruleMatcher,
                new ImportMerchantResolver(merchantService, merchantRuleRepository, ruleMatcher));
        nextTransactionId = 100L;
    }

    private Transaction tx(String description) {
        return Transaction.builder()
                .id(nextTransactionId++)
                .description(description)
                .amount(new BigDecimal("-25.00"))
                .build();
    }

    private List<Transaction> txs(String... descriptions) {
        return Arrays.stream(descriptions).map(this::tx).toList();
    }

    private static MerchantRule rule(Long id, Integer priority, Merchant merchant, String... keywords) {
        return MerchantRule.builder()
                .id(id)
                .keywords(List.of(keywords))
                .matchType(MatchType.OR)
                .priority(priority)
                .merchant(merchant)
                .build();
    }

    @Nested
    @DisplayName("early returns")
    class EarlyReturns {

        @Test
        @DisplayName("no target merchant returns no groups")
        void find_noTarget_returnsEmpty() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, null, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(previewed), previewed,
                    null, Map.of(KROGER_STORE, OTHER), true, LIMIT);

            assertThat(result).isEmpty();
            verifyNoInteractions(merchantService, merchantRuleRepository);
        }

        @Test
        @DisplayName("no links map returns no groups")
        void find_noLinks_returnsEmpty() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule other = rule(OTHER_RULE_ID, 5, OTHER, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(other, previewed), previewed,
                    TARGET, null, true, LIMIT);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("no matched transactions returns no groups")
        void find_noMatchedTransactions_returnsEmpty() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(List.of(), List.of(previewed), previewed,
                    TARGET, Map.of(), true, LIMIT);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("group kinds")
    class GroupKinds {

        @Test
        @DisplayName("a link to another merchant wins with reason LINK and no rule")
        void find_linkToOtherMerchant_groupsAsOtherWinsByLink() {
            MerchantRule previewed = rule(PREVIEWED_ID, 9, TARGET, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE, KROGER_STORE), List.of(previewed), previewed,
                    TARGET, Map.of(KROGER_STORE, OTHER), true, LIMIT);

            assertThat(result).singleElement().satisfies(overlap -> {
                assertThat(overlap.outcome()).isEqualTo(MerchantRuleOverlapOutcome.OTHER_WINS);
                assertThat(overlap.reason()).isEqualTo(MerchantRuleOverlapReason.LINK);
                assertThat(overlap.merchantId()).isEqualTo(OTHER.getId());
                assertThat(overlap.merchantName()).isEqualTo(OTHER.getName());
                assertThat(overlap.rule()).isNull();
                assertThat(overlap.descriptionCount()).isEqualTo(1);
                assertThat(overlap.transactionCount()).isEqualTo(2);
                assertThat(overlap.descriptions()).containsExactly(KROGER_STORE);
            });
        }

        @Test
        @DisplayName("a link to the target beats every rule and makes no group, even when another merchant's rule would win")
        void find_linkToTarget_makesNoGroupAndSkipsRules() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule other = rule(OTHER_RULE_ID, 5, OTHER, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(other, previewed), previewed,
                    TARGET, Map.of(KROGER_STORE, TARGET), true, LIMIT);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("another merchant's higher-ranked rule wins, naming that rule")
        void find_otherMerchantRuleWins_groupsAsOtherWinsWithItsRule() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule other = rule(OTHER_RULE_ID, 5, OTHER, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(other, previewed), previewed,
                    TARGET, Map.of(), false, LIMIT);

            assertThat(result).singleElement().satisfies(overlap -> {
                assertThat(overlap.outcome()).isEqualTo(MerchantRuleOverlapOutcome.OTHER_WINS);
                assertThat(overlap.reason()).isEqualTo(MerchantRuleOverlapReason.HIGHER_PRIORITY);
                assertThat(overlap.merchantId()).isEqualTo(OTHER.getId());
                assertThat(overlap.rule().id()).isEqualTo(OTHER_RULE_ID);
                assertThat(overlap.rule().merchantName()).isEqualTo(OTHER.getName());
                assertThat(overlap.rule().priority()).isEqualTo(5);
            });
        }

        @Test
        @DisplayName("another rule for the target merchant winning is not an overlap")
        void find_sameMerchantRuleWins_makesNoGroup() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule sibling = rule(OTHER_RULE_ID, 5, TARGET, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(sibling, previewed), previewed,
                    TARGET, Map.of(), true, LIMIT);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("a transaction no rule matches makes no group")
        void find_noRuleMatches_makesNoGroup() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs("SHELL OIL"), List.of(previewed), previewed,
                    TARGET, Map.of(), true, LIMIT);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("with withWins, the rule winning reports its strongest other-merchant rival only")
        void find_ruleWinsWithWins_groupsAgainstStrongestRival() {
            MerchantRule previewed = rule(PREVIEWED_ID, 9, TARGET, KROGER);
            MerchantRule strongRival = rule(OTHER_RULE_ID, 5, OTHER, KROGER);
            MerchantRule weakRival = rule(3L, 2, THIRD, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(previewed, strongRival, weakRival),
                    previewed, TARGET, Map.of(), true, LIMIT);

            assertThat(result).singleElement().satisfies(overlap -> {
                assertThat(overlap.outcome()).isEqualTo(MerchantRuleOverlapOutcome.THIS_RULE_WINS);
                assertThat(overlap.reason()).isEqualTo(MerchantRuleOverlapReason.HIGHER_PRIORITY);
                assertThat(overlap.merchantId()).isEqualTo(OTHER.getId());
                assertThat(overlap.rule().id()).isEqualTo(OTHER_RULE_ID);
            });
        }

        @Test
        @DisplayName("without withWins, the rule's own wins are not grouped")
        void find_ruleWinsWithoutWithWins_makesNoGroup() {
            MerchantRule previewed = rule(PREVIEWED_ID, 9, TARGET, KROGER);
            MerchantRule rival = rule(OTHER_RULE_ID, 5, OTHER, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(previewed, rival), previewed,
                    TARGET, Map.of(), false, LIMIT);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("the rule winning with only same-merchant or non-matching rivals makes no group")
        void find_ruleWinsWithNoOtherMerchantRival_makesNoGroup() {
            MerchantRule previewed = rule(PREVIEWED_ID, 9, TARGET, KROGER);
            MerchantRule sibling = rule(OTHER_RULE_ID, 5, TARGET, KROGER);
            MerchantRule unrelated = rule(3L, 2, THIRD, "shell");

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(previewed, sibling, unrelated),
                    previewed, TARGET, Map.of(), true, LIMIT);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("one merchant reached through two rules forms two groups")
        void find_sameMerchantTwoRules_formsOneGroupPerRule() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule fuelRule = rule(OTHER_RULE_ID, 5, OTHER, KROGER_FUEL);
            MerchantRule storeRule = rule(3L, 5, OTHER, "#123");

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_FUEL_STORE, KROGER_STORE),
                    List.of(fuelRule, storeRule, previewed), previewed, TARGET, Map.of(), false, LIMIT);

            assertThat(result)
                    .extracting(overlap -> overlap.rule().id(), MerchantRuleOverlapDto::merchantId)
                    .containsExactlyInAnyOrder(tuple(OTHER_RULE_ID, OTHER.getId()), tuple(3L, OTHER.getId()));
        }
    }

    @Nested
    @DisplayName("reasons")
    class Reasons {

        @Test
        @DisplayName("different priorities give HIGHER_PRIORITY")
        void reason_differentPriority_isHigherPriority() {
            MerchantRule winner = rule(5L, 3, OTHER, KROGER);
            MerchantRule loser = rule(1L, 1, TARGET, KROGER_FUEL);

            MerchantRuleOverlapReason reason = MerchantRuleOverlapFinder.reason(winner, loser);

            assertThat(reason).isEqualTo(MerchantRuleOverlapReason.HIGHER_PRIORITY);
        }

        @Test
        @DisplayName("equal priorities and longer keywords give LONGER_KEYWORDS")
        void reason_samePriorityLongerKeywords_isLongerKeywords() {
            MerchantRule winner = rule(5L, 1, OTHER, KROGER_FUEL);
            MerchantRule loser = rule(1L, 1, TARGET, KROGER);

            MerchantRuleOverlapReason reason = MerchantRuleOverlapFinder.reason(winner, loser);

            assertThat(reason).isEqualTo(MerchantRuleOverlapReason.LONGER_KEYWORDS);
        }

        @Test
        @DisplayName("equal priority and keyword length give LOWER_ID")
        void reason_tiedOnPriorityAndLength_isLowerId() {
            MerchantRule winner = rule(1L, 1, OTHER, KROGER);
            MerchantRule loser = rule(5L, 1, TARGET, "safewy");

            MerchantRuleOverlapReason reason = MerchantRuleOverlapFinder.reason(winner, loser);

            assertThat(reason).isEqualTo(MerchantRuleOverlapReason.LOWER_ID);
        }

        @Test
        @DisplayName("find reports LONGER_KEYWORDS when another merchant's longer rule takes the row")
        void find_otherRuleWinsOnKeywordLength_reportsLongerKeywords() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule other = rule(OTHER_RULE_ID, 1, OTHER, KROGER_FUEL);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_FUEL_STORE), List.of(other, previewed), previewed,
                    TARGET, Map.of(), false, LIMIT);

            assertThat(result).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::reason)
                    .containsExactly(tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LONGER_KEYWORDS));
        }

        @Test
        @DisplayName("find reports LOWER_ID when the rule beats an equal rival by id")
        void find_ruleWinsOnId_reportsLowerId() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule rival = rule(OTHER_RULE_ID, 1, OTHER, KROGER);

            List<MerchantRuleOverlapDto> result = finder.find(txs(KROGER_STORE), List.of(previewed, rival), previewed,
                    TARGET, Map.of(), true, LIMIT);

            assertThat(result).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::reason)
                    .containsExactly(tuple(MerchantRuleOverlapOutcome.THIS_RULE_WINS, MerchantRuleOverlapReason.LOWER_ID));
        }
    }

    @Nested
    @DisplayName("ordering and samples")
    class OrderingAndSamples {

        @Test
        @DisplayName("other-merchant wins come first, then bigger groups, then merchant name with unnamed last")
        void find_severalGroups_ordersByOutcomeCountThenName() {
            Merchant alpha = Merchant.builder().id(40L).name("Alpha").build();
            Merchant beta = Merchant.builder().id(41L).name("Beta").build();
            Merchant unnamed = Merchant.builder().id(42L).build();
            MerchantRule previewed = rule(PREVIEWED_ID, 9, TARGET, KROGER);
            MerchantRule rival = rule(OTHER_RULE_ID, 1, THIRD, KROGER);
            Map<String, Merchant> links = Map.of(
                    "KROGER BIG", OTHER,
                    "KROGER BETA", beta,
                    "KROGER ALPHA", alpha,
                    "KROGER NONAME", unnamed);
            List<Transaction> matched = txs(
                    "KROGER WON", "KROGER WON", "KROGER WON",
                    "KROGER NONAME", "KROGER BETA", "KROGER ALPHA",
                    "KROGER BIG", "KROGER BIG");

            List<MerchantRuleOverlapDto> result = finder.find(matched, List.of(previewed, rival), previewed,
                    TARGET, links, true, LIMIT);

            assertThat(result)
                    .extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::merchantId, MerchantRuleOverlapDto::transactionCount)
                    .containsExactly(
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, OTHER.getId(), 2),
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, alpha.getId(), 1),
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, beta.getId(), 1),
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, unnamed.getId(), 1),
                            tuple(MerchantRuleOverlapOutcome.THIS_RULE_WINS, THIRD.getId(), 3));
        }

        @Test
        @DisplayName("samples fold case and spacing, keep the first spelling, list the most used first and stop at sampleLimit")
        void find_manyDescriptions_foldsCountsAndCapsSamples() {
            MerchantRule previewed = rule(PREVIEWED_ID, 1, TARGET, KROGER);
            MerchantRule other = rule(OTHER_RULE_ID, 5, OTHER, KROGER);
            List<Transaction> matched = txs(
                    "KROGER #1", "kroger  #1", "Kroger #1",
                    "KROGER #3",
                    "KROGER #2", "KROGER #2");

            List<MerchantRuleOverlapDto> result = finder.find(matched, List.of(other, previewed), previewed,
                    TARGET, Map.of(), false, 2);

            assertThat(result).singleElement().satisfies(overlap -> {
                assertThat(overlap.descriptionCount()).isEqualTo(3);
                assertThat(overlap.transactionCount()).isEqualTo(6);
                assertThat(overlap.descriptions()).containsExactly("KROGER #1", "KROGER #2");
            });
        }
    }
}

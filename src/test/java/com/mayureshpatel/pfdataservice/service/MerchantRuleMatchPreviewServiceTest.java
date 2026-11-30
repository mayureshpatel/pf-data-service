package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchPreviewDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchPreviewRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchRowDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapOutcome;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapReason;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleRefDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleVerdict;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import com.mayureshpatel.pfdataservice.service.categorization.RuleOrdering;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Verifies {@link MerchantRuleMatchPreviewService}'s PF-905 verdicts, counts, row cap and
 * ordering, using mocked repositories and the real {@link RuleMatcher} so matching semantics are
 * the import ones.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MerchantRuleMatchPreviewService Unit Tests")
class MerchantRuleMatchPreviewServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long EDITED_RULE_ID = 7L;
    private static final Long OTHER_RULE_ID = 8L;
    private static final Long TARGET_ID = 10L;
    private static final String KROGER = "KROGER";
    private static final String KROGER_STORE = "KROGER #123";
    private static final String FUEL = "FUEL";
    private static final String SHELL = "SHELL";
    private static final String KROGER_NAME = "Kroger";
    private static final String FUEL_SUFFIX = " FUEL";
    private static final String AMOUNT = "-25.00";
    private static final String KROGER_KEYWORD = "kroger";
    private static final String KROGER_PREFIX = "KROGER ";
    private static final String FUEL_KEYWORD = "kroger fuel";
    private static final String FUEL_CENTER_NAME = "Kroger Fuel Center";
    private static final String LINKED_STORE_NAME = "Linked Store";
    private static final String KROGER_ONE = "KROGER #1";
    private static final String KROGER_FUEL_TWO = "KROGER FUEL #2";
    private static final String KROGER_LINKED = "KROGER LINKED";
    private static final OffsetDateTime BASE_DATE = OffsetDateTime.of(2026, 10, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final Merchant OWNED = Merchant.builder().id(60L).name("Owned Store").build();

    @Mock
    private MerchantRuleRepository merchantRuleRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private MerchantService merchantService;

    private MerchantRuleMatchPreviewService service;

    @BeforeEach
    void setUp() {
        service = new MerchantRuleMatchPreviewService(
                merchantRuleRepository, transactionRepository, merchantService, new RuleMatcher(),
                new MerchantRuleOverlapFinder(new RuleMatcher(),
                        new ImportMerchantResolver(merchantService, merchantRuleRepository, new RuleMatcher())));
    }

    private static Transaction tx(long id, String description, String amount, int day, Merchant merchant) {
        return Transaction.builder()
                .id(id)
                .description(description)
                .amount(new BigDecimal(amount))
                .transactionDate(BASE_DATE.plusDays(day))
                .account(Account.builder().id(3L).name("Checking").build())
                .merchant(merchant)
                .build();
    }

    private static Transaction bare(long id, String description, int day) {
        return tx(id, description, AMOUNT, day, null);
    }

    private static MerchantRule rule(Long id, int priority, String... keywords) {
        return MerchantRule.builder()
                .id(id)
                .keywords(List.of(keywords))
                .matchType(MatchType.OR)
                .priority(priority)
                .merchant(Merchant.builder().id(50L).name(KROGER_NAME).build())
                .build();
    }

    private static MerchantRuleMatchPreviewRequest request(Long ruleId, Integer priority, String... keywords) {
        return new MerchantRuleMatchPreviewRequest(ruleId, List.of(keywords), MatchType.OR, priority, null, null, null);
    }

    private void givenRules(MerchantRule... rules) {
        when(merchantRuleRepository.findByUserId(USER_ID)).thenReturn(List.of(rules));
    }

    private void givenCandidates(List<Transaction> candidates) {
        when(transactionRepository.findCandidatesByDescriptionKeywords(eq(USER_ID), anyList())).thenReturn(candidates);
    }

    private void givenLinks(Map<String, Long> links) {
        when(merchantService.findMatchingMerchantIds(eq(USER_ID), anyList())).thenReturn(links);
    }

    @Test
    @DisplayName("blank or empty keywords return an empty preview without reading any transaction or link")
    void preview_blankKeywords_returnsEmptyAndNeverQueriesTransactions() {
        // arrange
        givenRules();
        MerchantRuleMatchPreviewRequest blank = request(null, 0, "  ", "");
        MerchantRuleMatchPreviewRequest empty = new MerchantRuleMatchPreviewRequest(null, List.of(), null, null, null, null, null);
        MerchantRuleMatchPreviewRequest nullKeywords = new MerchantRuleMatchPreviewRequest(null, null, null, null, null, null, null);

        // act
        List<MerchantRuleMatchPreviewDto> results = List.of(
                service.preview(USER_ID, blank),
                service.preview(USER_ID, empty),
                service.preview(USER_ID, nullKeywords));

        // assert & verify
        assertThat(results).allSatisfy(result -> {
            assertThat(result.totalMatches()).isZero();
            assertThat(result.willAssignCount()).isZero();
            assertThat(result.losesToOtherRuleCount()).isZero();
            assertThat(result.alreadyHasMerchantCount()).isZero();
            assertThat(result.linkedCount()).isZero();
            assertThat(result.truncated()).isFalse();
            assertThat(result.rows()).isEmpty();
        });
        verifyNoInteractions(transactionRepository, merchantService);
    }

    @Test
    @DisplayName("a merchant-less, unlinked transaction only the draft matches is will-assign; rows the draft does not match are dropped")
    void preview_merchantlessMatchedOnlyByDraft_willAssign() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 5, SHELL));
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1), bare(2L, "SHELL OIL 123", 2)));
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER_KEYWORD));

        // assert & verify
        assertThat(result.totalMatches()).isEqualTo(1);
        assertThat(result.willAssignCount()).isEqualTo(1);
        assertThat(result.losesToOtherRuleCount()).isZero();
        assertThat(result.alreadyHasMerchantCount()).isZero();
        assertThat(result.linkedCount()).isZero();
        assertThat(result.truncated()).isFalse();
        assertThat(result.rows()).hasSize(1);
        MerchantRuleMatchRowDto row = result.rows().get(0);
        assertThat(row.transactionId()).isEqualTo(1L);
        assertThat(row.description()).isEqualTo(KROGER_STORE);
        assertThat(row.amount()).isEqualByComparingTo(AMOUNT);
        assertThat(row.date()).isEqualTo(BASE_DATE.plusDays(1));
        assertThat(row.accountName()).isEqualTo("Checking");
        assertThat(row.currentMerchant()).isNull();
        assertThat(row.verdict()).isEqualTo(MerchantRuleVerdict.WILL_ASSIGN);
        assertThat(row.otherRules()).isEmpty();
        assertThat(row.winningRule()).isNull();
    }

    @Test
    @DisplayName("a higher-priority saved rule that matches first wins and is named, and the row lists every other matching rule in order")
    void preview_higherPrioritySavedRule_losesAndNamesWinner() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 10, KROGER), rule(9L, 1, "STORE"));
        givenCandidates(List.of(bare(1L, "KROGER STORE #123", 1)));
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 5, KROGER_KEYWORD));

        // assert & verify
        assertThat(result.willAssignCount()).isZero();
        assertThat(result.losesToOtherRuleCount()).isEqualTo(1);
        MerchantRuleMatchRowDto row = result.rows().get(0);
        assertThat(row.verdict()).isEqualTo(MerchantRuleVerdict.LOSES_TO_OTHER_RULE);
        assertThat(row.winningRule()).isEqualTo(new MerchantRuleRefDto(OTHER_RULE_ID, List.of(KROGER), KROGER_NAME, 10));
        assertThat(row.otherRules()).containsExactly(
                new MerchantRuleRefDto(OTHER_RULE_ID, List.of(KROGER), KROGER_NAME, 10),
                new MerchantRuleRefDto(9L, List.of("STORE"), KROGER_NAME, 1));
    }

    @Test
    @DisplayName("at equal priority and specificity a new draft ranks after the saved rule (draft id sorts last)")
    void preview_equalPriorityAndSpecificity_newDraftLoses() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 0, KROGER));
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1)));
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER_KEYWORD));

        // assert & verify
        assertThat(result.losesToOtherRuleCount()).isEqualTo(1);
        assertThat(result.rows().get(0).winningRule().id()).isEqualTo(OTHER_RULE_ID);
    }

    @Test
    @DisplayName("a transaction that already has a merchant is already-has-merchant, never will-assign, and is not looked up for links")
    void preview_transactionWithMerchant_alreadyHasMerchant() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 0, FUEL));
        givenCandidates(List.of(tx(1L, KROGER_STORE + FUEL_SUFFIX, AMOUNT, 1, OWNED)));
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 99, KROGER));

        // assert & verify
        assertThat(result.totalMatches()).isEqualTo(1);
        assertThat(result.alreadyHasMerchantCount()).isEqualTo(1);
        assertThat(result.willAssignCount()).isZero();
        assertThat(result.losesToOtherRuleCount()).isZero();
        MerchantRuleMatchRowDto row = result.rows().get(0);
        assertThat(row.verdict()).isEqualTo(MerchantRuleVerdict.ALREADY_HAS_MERCHANT);
        assertThat(row.currentMerchant().id()).isEqualTo(60L);
        assertThat(row.currentMerchant().name()).isEqualTo("Owned Store");
        assertThat(row.otherRules()).extracting(MerchantRuleRefDto::id).containsExactly(OTHER_RULE_ID);
        verify(merchantService).findMatchingMerchantIds(USER_ID, List.of());
    }

    @Test
    @DisplayName("a merchant-less transaction with an exact description link is linked, even when it would otherwise win or lose")
    void preview_linkedDescription_linkedBeatsRules() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 10, KROGER));
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1), bare(2L, "KROGER #999", 2)));
        givenLinks(Map.of(KROGER_STORE, 60L));

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER));

        // assert & verify
        assertThat(result.linkedCount()).isEqualTo(1);
        assertThat(result.losesToOtherRuleCount()).isEqualTo(1);
        assertThat(result.rows()).extracting(MerchantRuleMatchRowDto::transactionId, MerchantRuleMatchRowDto::verdict)
                .containsExactly(
                        tuple(2L, MerchantRuleVerdict.LOSES_TO_OTHER_RULE),
                        tuple(1L, MerchantRuleVerdict.LINKED));
        assertThat(result.rows().get(1).winningRule()).isNull();
    }

    @Test
    @DisplayName("links are looked up once, in one batch of the distinct merchant-less matched descriptions only")
    void preview_linkLookup_isOneBatchOfDistinctMerchantlessDescriptions() {
        // arrange
        givenRules();
        givenCandidates(List.of(
                bare(1L, KROGER_STORE, 1),
                bare(2L, KROGER_STORE, 2),
                tx(3L, "KROGER #2", AMOUNT, 3, OWNED),
                bare(4L, SHELL, 4)));
        givenLinks(Map.of());

        // act
        service.preview(USER_ID, request(null, 0, KROGER));

        // assert & verify
        verify(merchantService).findMatchingMerchantIds(USER_ID, List.of(KROGER_STORE));
    }

    @Test
    @DisplayName("editing a rule replaces its saved version in the ordering, so the rule is never compared with itself")
    void preview_editingRule_replacesSavedVersion() {
        // arrange -- the saved version has the same priority and keyword, so if it stayed in the
        // ordering it would tie with the draft; it also matches a row the edited draft no longer does
        givenRules(rule(EDITED_RULE_ID, 0, KROGER, "OLDKEYWORD"));
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1), bare(2L, "OLDKEYWORD STORE", 2)));
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(EDITED_RULE_ID, 0, KROGER));

        // assert & verify
        assertThat(result.totalMatches()).isEqualTo(1);
        assertThat(result.rows()).singleElement().satisfies(row -> {
            assertThat(row.transactionId()).isEqualTo(1L);
            assertThat(row.verdict()).isEqualTo(MerchantRuleVerdict.WILL_ASSIGN);
            assertThat(row.otherRules()).isEmpty();
        });
    }

    @Test
    @DisplayName("changing an edited rule's priority flips its verdict against another rule")
    void preview_editingRule_priorityChangeFlipsVerdict() {
        // arrange
        when(merchantRuleRepository.findByUserId(USER_ID))
                .thenReturn(List.of(rule(OTHER_RULE_ID, 5, KROGER), rule(EDITED_RULE_ID, 1, KROGER)));
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1)));
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto unchanged = service.preview(USER_ID, request(EDITED_RULE_ID, 1, KROGER));
        MerchantRuleMatchPreviewDto raised = service.preview(USER_ID, request(EDITED_RULE_ID, 9, KROGER));

        // assert & verify
        assertThat(unchanged.rows().get(0).verdict()).isEqualTo(MerchantRuleVerdict.LOSES_TO_OTHER_RULE);
        assertThat(unchanged.rows().get(0).winningRule().id()).isEqualTo(OTHER_RULE_ID);
        assertThat(raised.rows().get(0).verdict()).isEqualTo(MerchantRuleVerdict.WILL_ASSIGN);
        assertThat(raised.rows().get(0).otherRules()).extracting(MerchantRuleRefDto::id).containsExactly(OTHER_RULE_ID);
    }

    @Test
    @DisplayName("160 matches give 50 rows and full counts, will-assign first then losing, newest first within each")
    void preview_over50Matches_truncatedRowsAndFullCounts() {
        // arrange -- 20 will-assign, 60 losing (also matched by a higher-priority rule), 40 with a
        // merchant and 40 linked, shuffled so input order cannot explain the output order
        List<Transaction> candidates = new ArrayList<>();
        long id = 1;
        for (int i = 0; i < 20; i++) {
            candidates.add(bare(id++, KROGER_PREFIX + i, i * 6));
        }
        for (int i = 0; i < 60; i++) {
            candidates.add(bare(id++, "KROGER PRIME " + i, i * 2 + 1));
        }
        for (int i = 0; i < 40; i++) {
            candidates.add(tx(id++, "KROGER OWNED " + i, "-10.00", i * 3 + 2, OWNED));
        }
        Map<String, Long> links = new java.util.HashMap<>();
        for (int i = 0; i < 40; i++) {
            String description = "KROGER LINKED " + i;
            candidates.add(bare(id++, description, i * 3));
            links.put(description, 60L);
        }
        Collections.shuffle(candidates, new Random(42));
        givenRules(rule(OTHER_RULE_ID, 10, "PRIME"));
        givenCandidates(candidates);
        givenLinks(links);

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER));

        // assert & verify
        assertThat(result.totalMatches()).isEqualTo(160);
        assertThat(result.willAssignCount()).isEqualTo(20);
        assertThat(result.losesToOtherRuleCount()).isEqualTo(60);
        assertThat(result.alreadyHasMerchantCount()).isEqualTo(40);
        assertThat(result.linkedCount()).isEqualTo(40);
        assertThat(result.truncated()).isTrue();
        assertThat(result.rows()).hasSize(MerchantRuleMatchPreviewService.MAX_ROWS);
        assertThat(result.willAssignIds()).hasSize(20);
        List<MerchantRuleMatchRowDto> will = result.rows().subList(0, 20);
        List<MerchantRuleMatchRowDto> loses = result.rows().subList(20, 50);
        assertThat(will).allMatch(row -> row.verdict() == MerchantRuleVerdict.WILL_ASSIGN);
        assertThat(loses).allMatch(row -> row.verdict() == MerchantRuleVerdict.LOSES_TO_OTHER_RULE);
        assertThat(will).isSortedAccordingTo(Comparator.comparing(MerchantRuleMatchRowDto::date).reversed());
        assertThat(loses).isSortedAccordingTo(Comparator.comparing(MerchantRuleMatchRowDto::date).reversed());
        assertThat(loses.get(0).date()).isEqualTo(BASE_DATE.plusDays(119));
        assertThat(loses.get(29).date()).isEqualTo(BASE_DATE.plusDays(61));
    }

    @Test
    @DisplayName("every id the draft would give a merchant is listed, even beyond the row cap, newest first and without the other verdicts")
    void preview_willAssignIds_coverEveryWillAssignMatch() {
        // arrange -- 70 merchant-less matches only the draft covers, 10 that a higher-priority rule
        // takes, and 5 that already have a merchant: only the first 70 belong in the id list
        List<Transaction> candidates = new ArrayList<>();
        long id = 1;
        for (int i = 0; i < 70; i++) {
            candidates.add(bare(id++, KROGER_PREFIX + i, i));
        }
        for (int i = 0; i < 10; i++) {
            candidates.add(bare(id++, "KROGER PRIME " + i, 200 + i));
        }
        for (int i = 0; i < 5; i++) {
            candidates.add(tx(id++, "KROGER OWNED " + i, "-10.00", 300 + i, OWNED));
        }
        givenRules(rule(OTHER_RULE_ID, 10, "PRIME"));
        givenCandidates(candidates);
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER));

        // assert & verify
        assertThat(result.rows()).hasSize(MerchantRuleMatchPreviewService.MAX_ROWS);
        assertThat(result.willAssignCount()).isEqualTo(70);
        assertThat(result.willAssignIds()).hasSize(70).doesNotHaveDuplicates();
        assertThat(result.willAssignIds()).containsExactlyInAnyOrderElementsOf(
                java.util.stream.LongStream.rangeClosed(1, 70).boxed().toList());
        // newest first, so a capped list keeps the newest rows
        assertThat(result.willAssignIds().get(0)).isEqualTo(70L);
    }

    @Test
    @DisplayName("the id list stops at the same cap one create-and-apply call accepts")
    void preview_willAssignIds_areCapped() {
        // arrange
        List<Transaction> candidates = new ArrayList<>();
        for (long i = 1; i <= MerchantRuleMatchPreviewDto.MAX_WILL_ASSIGN_IDS + 25; i++) {
            candidates.add(bare(i, KROGER_PREFIX + i, (int) (i % 300)));
        }
        givenRules();
        givenCandidates(candidates);
        givenLinks(Map.of());

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER));

        // assert & verify -- the count is exact, the id list is capped
        assertThat(result.willAssignCount()).isEqualTo(MerchantRuleMatchPreviewDto.MAX_WILL_ASSIGN_IDS + 25);
        assertThat(result.willAssignIds()).hasSize(MerchantRuleMatchPreviewDto.MAX_WILL_ASSIGN_IDS);
    }

    @Test
    @DisplayName("rows are ordered will-assign, losing, has-merchant, linked, newest first within each")
    void preview_rowsOrderedByVerdictThenNewestFirst() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 10, "PRIME"));
        givenCandidates(List.of(
                tx(1L, KROGER, "-1.00", 9, OWNED),
                bare(2L, "KROGER PRIME", 8),
                bare(3L, KROGER, 1),
                bare(4L, "KROGER PRIME", 2),
                tx(5L, KROGER, "-1.00", 3, OWNED),
                bare(6L, "KROGER LINK", 5),
                bare(7L, "KROGER LINK", 6)));
        givenLinks(Map.of("KROGER LINK", 60L));

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER));

        // assert & verify
        assertThat(result.rows()).extracting(MerchantRuleMatchRowDto::transactionId)
                .containsExactly(3L, 2L, 4L, 1L, 5L, 7L, 6L);
    }

    @Test
    @DisplayName("an AND draft with an amount range matches through the shared RuleMatcher (absolute amount, inclusive bounds, case-insensitive)")
    void preview_andRuleAndAmountRange_useRuleMatcher() {
        // arrange
        givenRules();
        givenCandidates(List.of(
                tx(1L, KROGER_STORE + FUEL_SUFFIX, AMOUNT, 1, null),
                tx(2L, "KROGER PRIME", AMOUNT, 2, null),
                tx(3L, KROGER_STORE + FUEL_SUFFIX, "-5.00", 3, null),
                tx(4L, KROGER_STORE + FUEL_SUFFIX, "60.00", 4, null),
                tx(5L, FUEL_KEYWORD, "50.00", 5, null)));
        givenLinks(Map.of());
        MerchantRuleMatchPreviewRequest andRequest = new MerchantRuleMatchPreviewRequest(
                null, List.of(KROGER, FUEL), MatchType.AND, 0, BigDecimal.TEN, new BigDecimal("50"), null);

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, andRequest);

        // assert & verify
        assertThat(result.totalMatches()).isEqualTo(2);
        assertThat(result.rows()).extracting(MerchantRuleMatchRowDto::transactionId).containsExactly(5L, 1L);
    }

    @Test
    @DisplayName("a null match type defaults to OR and a null priority defaults to 0")
    void preview_nullMatchTypeAndPriority_defaultToOrAndZero() {
        // arrange -- a priority-1 rule beats the draft, a priority-0 shorter rule loses to it
        givenRules(rule(OTHER_RULE_ID, 1, SHELL), rule(9L, 0, "KROG"));
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1), bare(2L, "SHELL OIL", 2)));
        givenLinks(Map.of());
        MerchantRuleMatchPreviewRequest defaults = new MerchantRuleMatchPreviewRequest(
                null, List.of(KROGER, SHELL), null, null, null, null, null);

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, defaults);

        // assert & verify
        assertThat(result.rows()).extracting(MerchantRuleMatchRowDto::transactionId, MerchantRuleMatchRowDto::verdict)
                .containsExactly(
                        tuple(1L, MerchantRuleVerdict.WILL_ASSIGN),
                        tuple(2L, MerchantRuleVerdict.LOSES_TO_OTHER_RULE));
    }

    @Test
    @DisplayName("only the calling user's rules, links and transactions are read, with the draft's non-blank keywords")
    void preview_onlyCallersData() {
        // arrange
        givenRules();
        givenCandidates(List.of());
        givenLinks(Map.of());

        // act
        service.preview(USER_ID, request(null, 0, KROGER, " ", FUEL));

        // assert & verify
        verify(merchantRuleRepository).findByUserId(USER_ID);
        verify(transactionRepository).findCandidatesByDescriptionKeywords(USER_ID, List.of(KROGER, FUEL));
    }

    @Test
    @DisplayName("a ruleId that is not one of the caller's own rules is a not-found, and no transactions are read")
    void preview_foreignOrUnknownRuleId_throwsNotFound() {
        // arrange
        givenRules(rule(OTHER_RULE_ID, 0, KROGER));

        // act & assert & verify
        assertThatThrownBy(() -> service.preview(USER_ID, request(99L, 0, KROGER)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Rule not found");
        verifyNoInteractions(transactionRepository);
    }

    @Test
    @DisplayName("a foreign ruleId is a not-found even when the keywords are empty")
    void preview_foreignRuleIdWithEmptyKeywords_throwsNotFound() {
        // arrange
        givenRules();
        MerchantRuleMatchPreviewRequest empty = new MerchantRuleMatchPreviewRequest(99L, List.of(), null, null, null, null, null);

        // act & assert & verify
        assertThatThrownBy(() -> service.preview(USER_ID, empty))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(transactionRepository);
    }

    @Test
    @DisplayName("the target merchant is validated as the caller's and named in the output")
    void preview_targetMerchant_namedInOutput() {
        // arrange
        givenRules();
        givenCandidates(List.of(bare(1L, KROGER_STORE, 1)));
        when(merchantService.requireOwnedMerchant(USER_ID, TARGET_ID)).thenReturn(Merchant.builder().id(TARGET_ID).name(KROGER_NAME).build());
        MerchantRuleMatchPreviewRequest withTarget = new MerchantRuleMatchPreviewRequest(
                null, List.of(KROGER), null, null, null, null, TARGET_ID);

        // act
        MerchantRuleMatchPreviewDto result = service.preview(USER_ID, withTarget);

        // assert & verify
        assertThat(result.targetMerchantName()).isEqualTo(KROGER_NAME);
        assertThat(result.willAssignCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("a target merchant that is not the caller's is a not-found, and no transactions are read")
    void preview_foreignTargetMerchant_throwsNotFound() {
        // arrange
        givenRules();
        when(merchantService.requireOwnedMerchant(USER_ID, 99L)).thenThrow(new ResourceNotFoundException("Merchant not found."));
        MerchantRuleMatchPreviewRequest foreign = new MerchantRuleMatchPreviewRequest(
                null, List.of(KROGER), null, null, null, null, 99L);

        // act & assert & verify
        assertThatThrownBy(() -> service.preview(USER_ID, foreign))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Merchant not found.");
        verifyNoInteractions(transactionRepository);
        verify(merchantService, never()).findMatchingMerchantIds(eq(USER_ID), anyList());
    }

    /**
     * PF-981 overlaps: descriptions the draft matches that another merchant takes (by link or a
     * rule ranked ahead), or that the draft takes from another merchant's rule, grouped with the
     * reason in the rule order's own terms. Winners come from the real import resolver.
     */
    @Nested
    @DisplayName("overlaps (PF-981)")
    class Overlaps {

        private final Merchant kroger = Merchant.builder().id(TARGET_ID).name(KROGER_NAME).build();
        private final Merchant fuel = Merchant.builder().id(21L).name(FUEL_CENTER_NAME).build();
        private final Merchant pharmacy = Merchant.builder().id(31L).name("Kroger Pharmacy").build();
        private final Merchant grocer = Merchant.builder().id(41L).name("Grocer").build();
        private final Merchant linkedMerchant = Merchant.builder().id(51L).name(LINKED_STORE_NAME).build();

        private MerchantRule ruleFor(long id, int priority, Merchant merchant, String... keywords) {
            return MerchantRule.builder().id(id).keywords(List.of(keywords)).matchType(MatchType.OR)
                    .priority(priority).merchant(merchant).build();
        }

        private MerchantRuleMatchPreviewRequest draft(int priority) {
            return new MerchantRuleMatchPreviewRequest(null, List.of(KROGER_KEYWORD), MatchType.OR, priority, null, null, TARGET_ID);
        }

        @Test
        @DisplayName("should group other-merchant wins by link, higher priority and longer keywords, biggest first")
        void shouldGroupOtherMerchantWins() {
            // arrange
            MerchantRule fuelRule = ruleFor(20L, 0, fuel, FUEL_KEYWORD);
            MerchantRule pharmacyRule = ruleFor(30L, 5, pharmacy, "kroger rx");
            givenRules(fuelRule, pharmacyRule);
            givenCandidates(List.of(
                    bare(1L, KROGER_ONE, 1),
                    bare(2L, KROGER_FUEL_TWO, 2),
                    bare(3L, "Kroger Fuel #2", 3),
                    bare(4L, "KROGER FUEL #3", 4),
                    bare(5L, "KROGER RX 77", 5),
                    bare(6L, KROGER_LINKED, 6)));
            when(merchantService.requireOwnedMerchant(USER_ID, TARGET_ID)).thenReturn(kroger);
            when(merchantService.findMatchingMerchants(eq(USER_ID), anyList())).thenReturn(Map.of(KROGER_LINKED, linkedMerchant));

            // act
            List<MerchantRuleOverlapDto> overlaps = service.preview(USER_ID, draft(0)).overlaps();

            // assert & verify
            assertThat(overlaps).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::reason,
                            MerchantRuleOverlapDto::merchantName, MerchantRuleOverlapDto::descriptionCount,
                            MerchantRuleOverlapDto::transactionCount)
                    .containsExactly(
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LONGER_KEYWORDS, FUEL_CENTER_NAME, 2, 3),
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.HIGHER_PRIORITY, "Kroger Pharmacy", 1, 1),
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LINK, LINKED_STORE_NAME, 1, 1));
            assertThat(overlaps.get(0).descriptions()).containsExactly(KROGER_FUEL_TWO, "KROGER FUEL #3");
            assertThat(overlaps.get(0).rule().id()).isEqualTo(20L);
            assertThat(overlaps.get(2).rule()).isNull();
        }

        @Test
        @DisplayName("should report this rule winning by priority, and losing a full tie to the lower id")
        void shouldReportThisRuleWinsAndLowerId() {
            // arrange
            givenRules(ruleFor(40L, 0, grocer, KROGER_KEYWORD));
            givenCandidates(List.of(bare(1L, KROGER_ONE, 1)));
            when(merchantService.requireOwnedMerchant(USER_ID, TARGET_ID)).thenReturn(kroger);

            // act
            List<MerchantRuleOverlapDto> winning = service.preview(USER_ID, draft(5)).overlaps();
            List<MerchantRuleOverlapDto> tied = service.preview(USER_ID, draft(0)).overlaps();

            // assert & verify
            assertThat(winning).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::reason, MerchantRuleOverlapDto::merchantName)
                    .containsExactly(tuple(MerchantRuleOverlapOutcome.THIS_RULE_WINS, MerchantRuleOverlapReason.HIGHER_PRIORITY, "Grocer"));
            assertThat(tied).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::reason)
                    .containsExactly(tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LOWER_ID));
        }

        @Test
        @DisplayName("should name the same winner import picks, with a reason that agrees with the rule order")
        void shouldAgreeWithImportAndRuleOrdering() {
            // arrange
            List<MerchantRule> saved = new ArrayList<>();
            Merchant[] others = {fuel, pharmacy, grocer};
            Random random = new Random(981);
            for (int i = 0; i < 30; i++) {
                String keyword = random.nextBoolean() ? KROGER_KEYWORD : "kroger " + (char) ('a' + random.nextInt(3));
                saved.add(ruleFor(100L + i, random.nextInt(3), others[i % 3], keyword));
            }
            givenRules(saved.toArray(MerchantRule[]::new));
            List<Transaction> candidates = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                candidates.add(bare(i + 1L, KROGER_PREFIX + (char) ('a' + random.nextInt(4)) + " #" + i, i));
            }
            givenCandidates(candidates);
            when(merchantService.requireOwnedMerchant(USER_ID, TARGET_ID)).thenReturn(kroger);
            ImportMerchantResolver resolver = new ImportMerchantResolver(merchantService, merchantRuleRepository, new RuleMatcher());
            MerchantRule draftRule = MerchantRule.builder().id(Long.MAX_VALUE).keywords(List.of(KROGER_KEYWORD))
                    .matchType(MatchType.OR).priority(1).merchant(kroger).build();
            List<MerchantRule> ranked = RuleOrdering.rank(saved, draftRule, null);

            // act
            List<MerchantRuleOverlapDto> overlaps = service.preview(USER_ID, draft(1)).overlaps();

            // assert & verify
            assertThat(overlaps).isNotEmpty();
            for (MerchantRuleOverlapDto overlap : overlaps) {
                String sample = overlap.descriptions().get(0);
                MerchantRule importWinner = resolver.firstMatchingRule(ranked, new ImportMerchantResolver.ImportRow(sample, new BigDecimal(AMOUNT)));
                if (overlap.outcome() == MerchantRuleOverlapOutcome.OTHER_WINS) {
                    assertThat(importWinner.getId()).isEqualTo(overlap.rule().id());
                    MerchantRule rule = saved.stream().filter(r -> r.getId().equals(overlap.rule().id())).findFirst().orElseThrow();
                    assertThat(RuleOrdering.compare(rule, draftRule)).isNegative();
                } else {
                    assertThat(importWinner.getId()).isEqualTo(Long.MAX_VALUE);
                }
            }
        }

        @Test
        @DisplayName("should ignore links and rules that point at the target, and an edited draft's own saved copy")
        void shouldIgnoreTargetAndSavedCopy() {
            // arrange
            MerchantRule savedCopy = ruleFor(EDITED_RULE_ID, 0, grocer, KROGER_KEYWORD);
            MerchantRule targetRule = ruleFor(70L, 9, kroger, KROGER_KEYWORD);
            givenRules(savedCopy, targetRule);
            givenCandidates(List.of(bare(1L, KROGER_ONE, 1), bare(2L, "KROGER OWN LINK", 2)));
            when(merchantService.requireOwnedMerchant(USER_ID, TARGET_ID)).thenReturn(kroger);
            when(merchantService.findMatchingMerchants(eq(USER_ID), anyList())).thenReturn(Map.of("KROGER OWN LINK", kroger));
            MerchantRuleMatchPreviewRequest edited = new MerchantRuleMatchPreviewRequest(
                    EDITED_RULE_ID, List.of(KROGER_KEYWORD), MatchType.OR, 0, null, null, TARGET_ID);

            // act
            MerchantRuleMatchPreviewDto result = service.preview(USER_ID, edited);

            // assert & verify
            assertThat(result.overlaps()).isEmpty();
            verify(merchantService, never()).findMatchingMerchantIds(eq(USER_ID), anyList());
        }

        @Test
        @DisplayName("should report only the strongest rival when rules for two other merchants match")
        void shouldReportStrongestRival() {
            // arrange
            givenRules(ruleFor(40L, 1, grocer, KROGER_KEYWORD), ruleFor(41L, 2, pharmacy, KROGER_KEYWORD));
            givenCandidates(List.of(bare(1L, KROGER_ONE, 1)));
            when(merchantService.requireOwnedMerchant(USER_ID, TARGET_ID)).thenReturn(kroger);

            // act
            List<MerchantRuleOverlapDto> overlaps = service.preview(USER_ID, draft(5)).overlaps();

            // assert & verify
            assertThat(overlaps).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::merchantName)
                    .containsExactly(tuple(MerchantRuleOverlapOutcome.THIS_RULE_WINS, "Kroger Pharmacy"));
        }

        @Test
        @DisplayName("should return no overlaps without a target merchant")
        void shouldBeEmptyWithoutTarget() {
            // arrange
            givenRules(ruleFor(20L, 0, fuel, FUEL_KEYWORD));
            givenCandidates(List.of(bare(1L, KROGER_FUEL_TWO, 1)));
            givenLinks(Map.of());

            // act
            MerchantRuleMatchPreviewDto result = service.preview(USER_ID, request(null, 0, KROGER_KEYWORD));

            // assert & verify
            assertThat(result.overlaps()).isEmpty();
            verify(merchantService, never()).findMatchingMerchants(eq(USER_ID), anyList());
        }
    }

    /**
     * PF-985 losses: for a saved rule, the descriptions import would give to another merchant,
     * by a link or a rule ranked ahead of it, without the descriptions the rule itself wins.
     */
    @Nested
    @DisplayName("losses (PF-985)")
    class Losses {

        private final Merchant kroger = Merchant.builder().id(TARGET_ID).name(KROGER_NAME).build();
        private final Merchant fuel = Merchant.builder().id(21L).name(FUEL_CENTER_NAME).build();
        private final Merchant grocer = Merchant.builder().id(41L).name("Grocer").build();
        private final Merchant linkedMerchant = Merchant.builder().id(51L).name(LINKED_STORE_NAME).build();

        private MerchantRule ruleFor(long id, int priority, Merchant merchant, String... keywords) {
            return MerchantRule.builder().id(id).keywords(List.of(keywords)).matchType(MatchType.OR)
                    .priority(priority).merchant(merchant).build();
        }

        @Test
        @DisplayName("should list where another merchant wins, by rule or link, and leave out what the rule wins")
        void shouldListOnlyLosses() {
            // arrange
            MerchantRule own = ruleFor(EDITED_RULE_ID, 0, kroger, KROGER_KEYWORD);
            MerchantRule fuelRule = ruleFor(20L, 0, fuel, FUEL_KEYWORD);
            MerchantRule grocerRule = ruleFor(40L, 0, grocer, KROGER_KEYWORD);
            givenCandidates(List.of(
                    bare(1L, KROGER_ONE, 1),
                    bare(2L, KROGER_FUEL_TWO, 2),
                    bare(3L, KROGER_LINKED, 3)));
            when(merchantService.findMatchingMerchants(eq(USER_ID), anyList())).thenReturn(Map.of(KROGER_LINKED, linkedMerchant));

            // act
            List<MerchantRuleOverlapDto> losses = service.losses(USER_ID, List.of(own, fuelRule, grocerRule), own);

            // assert & verify
            assertThat(losses).extracting(MerchantRuleOverlapDto::outcome, MerchantRuleOverlapDto::reason,
                            MerchantRuleOverlapDto::merchantName, MerchantRuleOverlapDto::descriptionCount)
                    .containsExactlyInAnyOrder(
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LONGER_KEYWORDS, FUEL_CENTER_NAME, 1),
                            tuple(MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LINK, LINKED_STORE_NAME, 1));
            verifyNoInteractions(merchantRuleRepository);
        }

        @Test
        @DisplayName("should list up to 50 of a loss group's descriptions while counting all of them")
        void shouldCapDescriptionsAtFifty() {
            // arrange
            MerchantRule own = ruleFor(EDITED_RULE_ID, 0, kroger, KROGER_KEYWORD);
            MerchantRule fuelRule = ruleFor(20L, 0, fuel, FUEL_KEYWORD);
            List<Transaction> candidates = new ArrayList<>();
            for (int i = 0; i < 60; i++) {
                candidates.add(bare(i + 1L, "KROGER FUEL #" + i, i));
            }
            givenCandidates(candidates);
            when(merchantService.findMatchingMerchants(eq(USER_ID), anyList())).thenReturn(Map.of());

            // act
            List<MerchantRuleOverlapDto> losses = service.losses(USER_ID, List.of(own, fuelRule), own);

            // assert & verify
            assertThat(losses).hasSize(1);
            assertThat(losses.get(0).descriptionCount()).isEqualTo(60);
            assertThat(losses.get(0).descriptions()).hasSize(MerchantRuleOverlapDto.MAX_LOSS_DESCRIPTIONS);
        }

        @Test
        @DisplayName("should return no losses, reading nothing, for a rule without a merchant or a keyword")
        void shouldBeEmptyWithoutMerchantOrKeyword() {
            // arrange
            MerchantRule noMerchant = ruleFor(EDITED_RULE_ID, 0, null, KROGER_KEYWORD);
            MerchantRule blank = ruleFor(9L, 0, kroger, " ");

            // act
            List<MerchantRuleOverlapDto> withoutMerchant = service.losses(USER_ID, List.of(noMerchant), noMerchant);
            List<MerchantRuleOverlapDto> withoutKeyword = service.losses(USER_ID, List.of(blank), blank);

            // assert & verify
            assertThat(withoutMerchant).isEmpty();
            assertThat(withoutKeyword).isEmpty();
            verifyNoInteractions(transactionRepository, merchantService);
        }
    }
}

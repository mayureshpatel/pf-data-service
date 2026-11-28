package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCoverageDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCoverageRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleRefDto;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Verifies {@link MerchantRuleCoverageService} (PF-984): a description counts as covered only when
 * the rule import would pick for it points at the requested merchant, using mocked repositories and
 * the real {@link RuleMatcher} so matching semantics are the import ones.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MerchantRuleCoverageService Unit Tests")
class MerchantRuleCoverageServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long KROGER_ID = 50L;
    private static final Long FUEL_ID = 51L;
    private static final String KEYWORD = "KROGER";
    private static final String STORE = "KROGER #431";
    private static final String FUEL_STORE = "KROGER FUEL #12";
    private static final Merchant KROGER = Merchant.builder().id(KROGER_ID).name("Kroger").build();
    private static final Merchant FUEL = Merchant.builder().id(FUEL_ID).name("Kroger Fuel Center").build();

    @Mock
    private MerchantRuleRepository merchantRuleRepository;
    @Mock
    private MerchantService merchantService;

    private MerchantRuleCoverageService service;

    @BeforeEach
    void setUp() {
        service = new MerchantRuleCoverageService(merchantRuleRepository, merchantService,
                new ImportMerchantResolver(merchantService, merchantRuleRepository, new RuleMatcher()));
    }

    private static MerchantRule rule(Long id, Merchant merchant, String... keywords) {
        return MerchantRule.builder()
                .id(id)
                .keywords(List.of(keywords))
                .matchType(MatchType.OR)
                .priority(0)
                .merchant(merchant)
                .build();
    }

    private void givenRules(MerchantRule... rules) {
        when(merchantService.requireOwnedMerchant(USER_ID, KROGER_ID)).thenReturn(KROGER);
        when(merchantRuleRepository.findByUserId(USER_ID)).thenReturn(List.of(rules));
    }

    private MerchantRuleCoverageDto coverage(String... descriptions) {
        return service.coverage(USER_ID, new MerchantRuleCoverageRequest(KROGER_ID, List.of(descriptions)));
    }

    @Test
    @DisplayName("should cover a description when this merchant's rule wins it")
    void coverage_ownRuleWins_coversDescription() {
        // arrange
        givenRules(rule(7L, KROGER, KEYWORD));

        // act
        MerchantRuleCoverageDto result = coverage(STORE);

        // assert & verify
        assertThat(result.merchantId()).isEqualTo(KROGER_ID);
        assertThat(result.coveredDescriptions()).containsExactly(STORE);
        assertThat(result.rules()).extracting(MerchantRuleRefDto::id).containsExactly(7L);
        assertThat(result.rules().get(0).merchantName()).isEqualTo("Kroger");
    }

    @Test
    @DisplayName("should not cover a description another merchant's higher-ranked rule wins")
    void coverage_otherRuleRanksFirst_notCovered() {
        // arrange
        givenRules(rule(8L, FUEL, "KROGER FUEL"), rule(7L, KROGER, KEYWORD));

        // act
        MerchantRuleCoverageDto result = coverage(STORE, FUEL_STORE);

        // assert & verify
        assertThat(result.coveredDescriptions()).containsExactly(STORE);
        assertThat(result.rules()).extracting(MerchantRuleRefDto::id).containsExactly(7L);
    }

    @Test
    @DisplayName("should not count a rule with an amount range, since a description has no amount")
    void coverage_amountRangeRule_notCovered() {
        // arrange
        MerchantRule ranged = MerchantRule.builder()
                .id(7L)
                .keywords(List.of(KEYWORD))
                .matchType(MatchType.OR)
                .priority(0)
                .minAmount(new BigDecimal("1.00"))
                .merchant(KROGER)
                .build();
        givenRules(ranged);

        // act
        MerchantRuleCoverageDto result = coverage(STORE);

        // assert & verify
        assertThat(result.coveredDescriptions()).isEmpty();
        assertThat(result.rules()).isEmpty();
    }

    @Test
    @DisplayName("should list each covered description and winning rule once, in rule order")
    void coverage_duplicates_listedOnceInRuleOrder() {
        // arrange
        givenRules(rule(9L, KROGER, "#431"), rule(7L, KROGER, KEYWORD));

        // act
        MerchantRuleCoverageDto result = coverage(FUEL_STORE, STORE, STORE);

        // assert & verify
        assertThat(result.coveredDescriptions()).containsExactly(FUEL_STORE, STORE);
        assertThat(result.rules()).extracting(MerchantRuleRefDto::id).containsExactly(9L, 7L);
    }

    @Test
    @DisplayName("should throw for a merchant that is not the caller's, before reading rules")
    void coverage_foreignMerchant_throws() {
        // arrange
        when(merchantService.requireOwnedMerchant(USER_ID, KROGER_ID))
                .thenThrow(new ResourceNotFoundException("Merchant not found."));

        // act & assert & verify
        assertThatThrownBy(() -> coverage(STORE)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(merchantRuleRepository);
    }
}

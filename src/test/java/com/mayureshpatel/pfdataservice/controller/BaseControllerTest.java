package com.mayureshpatel.pfdataservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mayureshpatel.pfdataservice.config.SecurityConfig;
import com.mayureshpatel.pfdataservice.config.RefreshTokenProperties;
import com.mayureshpatel.pfdataservice.security.JwtAuthenticationFilter;
import com.mayureshpatel.pfdataservice.security.JwtService;
import com.mayureshpatel.pfdataservice.security.RefreshCookieFactory;
import com.mayureshpatel.pfdataservice.security.SecurityService;
import com.mayureshpatel.pfdataservice.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base class for all Controller tests to ensure ApplicationContext reuse.
 * By defining all shared mocks here, Spring caches the context for the entire suite.
 */
@WebMvcTest
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, RefreshCookieFactory.class})
@EnableConfigurationProperties(RefreshTokenProperties.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class BaseControllerTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    // --- Shared Mocks ---
    // Centralizing all mocks here ensures the ApplicationContext is identical across all controller tests.
    // This allows Spring to reuse the context and avoids expensive context reloads.

    @MockitoBean
    protected AccountService accountService;
    @MockitoBean
    protected AccountTypeService accountTypeService;
    @MockitoBean
    protected AuthenticationService authenticationService;
    @MockitoBean
    protected RegistrationService registrationService;
    @MockitoBean
    protected BudgetService budgetService;
    @MockitoBean
    protected CategoryService categoryService;
    @MockitoBean
    protected CategoryBatchService categoryBatchService;
    @MockitoBean
    protected CategoryRuleService categoryRuleService;
    @MockitoBean
    protected MerchantRuleService merchantRuleService;
    @MockitoBean
    protected RuleMatchPreviewService ruleMatchPreviewService;
    @MockitoBean
    protected MerchantRuleMatchPreviewService merchantRuleMatchPreviewService;
    @MockitoBean
    protected MerchantRuleApplyService merchantRuleApplyService;
    @MockitoBean
    protected MerchantRuleCoverageService merchantRuleCoverageService;
    @MockitoBean
    protected DashboardService dashboardService;
    @MockitoBean
    protected RecurringTransactionService recurringTransactionService;
    @MockitoBean
    protected TransactionService transactionService;
    @MockitoBean
    protected TransactionDescriptionService transactionDescriptionService;
    @MockitoBean
    protected TransactionRuleCoverageService transactionRuleCoverageService;
    @MockitoBean
    protected RuleApplicationUndoService ruleApplicationUndoService;
    @MockitoBean
    protected RuleApplicationService ruleApplicationService;
    @MockitoBean
    protected TransactionImportService transactionImportService;
    @MockitoBean
    protected UserService userService;
    @MockitoBean
    protected JwtService jwtService;
    @MockitoBean(name = "ss")
    protected SecurityService securityService;
    @MockitoBean
    protected SnapshotService snapshotService;
    @MockitoBean
    protected ExploreService exploreService;
    @MockitoBean
    protected ExploreToday exploreToday;
    @MockitoBean
    protected NetWorthService netWorthService;
    @MockitoBean
    protected CurrencyService currencyService;
    @MockitoBean
    protected MerchantService merchantService;

    @MockitoBean
    protected DescriptionLinkService descriptionLinkService;
    @MockitoBean
    protected TagService tagService;

    @BeforeEach
    void setUpSecurityMocks() {
        org.mockito.Mockito.when(securityService.isAccountOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isTransactionOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isCategoryOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isRuleOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isMerchantRuleOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isBudgetOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isRecurringTransactionOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isMerchantOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(securityService.isTagOwner(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
    }

    // User ID constant for convenience
    protected static final long USER_ID = 1L;
}

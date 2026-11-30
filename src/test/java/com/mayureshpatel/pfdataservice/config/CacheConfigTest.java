package com.mayureshpatel.pfdataservice.config;

import com.mayureshpatel.pfdataservice.domain.account.AccountType;
import com.mayureshpatel.pfdataservice.domain.currency.Currency;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeCreateRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeDto;
import com.mayureshpatel.pfdataservice.repository.account.AccountTypeRepository;
import com.mayureshpatel.pfdataservice.repository.currency.CurrencyRepository;
import com.mayureshpatel.pfdataservice.service.AccountTypeService;
import com.mayureshpatel.pfdataservice.service.CurrencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = {CacheConfig.class, CurrencyService.class, AccountTypeService.class})
@DisplayName("CacheConfig Integration Tests")
class CacheConfigTest {

    private static final String ACCOUNT_TYPE_SAVINGS = "SAVINGS";

    @Autowired
    private CurrencyService currencyService;

    @MockitoBean
    private CurrencyRepository currencyRepository;

    @Autowired
    private AccountTypeService accountTypeService;

    @MockitoBean
    private AccountTypeRepository accountTypeRepository;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void clearCaches() {
        for (String name : cacheManager.getCacheNames()) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    @Nested
    @DisplayName("currencies cache")
    class CurrenciesCacheTests {
        @Test
        @DisplayName("should serve repeated getAllActiveCurrencies calls from the cache, not the repository")
        void shouldServeRepeatedCallsFromCache() {
            Currency usd = Currency.builder().code("USD").name("US Dollar").active(true).build();
            when(currencyRepository.findByIsActive()).thenReturn(List.of(usd));

            List<Currency> first = currencyService.getAllActiveCurrencies();
            List<Currency> second = currencyService.getAllActiveCurrencies();
            List<Currency> third = currencyService.getAllActiveCurrencies();

            assertEquals(first, second);
            assertEquals(first, third);
            verify(currencyRepository, times(1)).findByIsActive();
        }
    }

    @Nested
    @DisplayName("account types cache (PF-322)")
    class AccountTypesCacheTests {
        @Test
        @DisplayName("should serve repeated getAllActiveAccountTypes calls from the cache, not the repository")
        void shouldServeRepeatedCallsFromCache() {
            AccountType checking = AccountType.builder().code("CHECKING").label("Checking").active(true).build();
            when(accountTypeRepository.findByIsActiveTrueOrderBySortOrder()).thenReturn(List.of(checking));

            List<AccountTypeDto> first = accountTypeService.getAllActiveAccountTypes();
            List<AccountTypeDto> second = accountTypeService.getAllActiveAccountTypes();

            assertEquals(first, second);
            verify(accountTypeRepository, times(1)).findByIsActiveTrueOrderBySortOrder();
        }

        @Test
        @DisplayName("should evict the cache on create, so the next list call reflects the new type immediately")
        void shouldEvictCacheOnCreate() {
            AccountType checking = AccountType.builder().code("CHECKING").label("Checking").active(true).build();
            when(accountTypeRepository.findByIsActiveTrueOrderBySortOrder()).thenReturn(List.of(checking));
            accountTypeService.getAllActiveAccountTypes();

            AccountType savings = AccountType.builder().code(ACCOUNT_TYPE_SAVINGS).label("Savings").active(true).build();
            when(accountTypeRepository.findByIsActiveTrueOrderBySortOrder()).thenReturn(List.of(checking, savings));
            accountTypeService.create(AccountTypeCreateRequest.builder().code(ACCOUNT_TYPE_SAVINGS).label("Savings").build());
            List<AccountTypeDto> afterCreate = accountTypeService.getAllActiveAccountTypes();

            assertEquals(2, afterCreate.size());
            verify(accountTypeRepository, times(2)).findByIsActiveTrueOrderBySortOrder();
        }

        @Test
        @DisplayName("should evict the cache on delete, so the next list call reflects the removal immediately")
        void shouldEvictCacheOnDelete() {
            AccountType checking = AccountType.builder().code("CHECKING").label("Checking").active(true).build();
            AccountType savings = AccountType.builder().code(ACCOUNT_TYPE_SAVINGS).label("Savings").active(true).build();
            when(accountTypeRepository.findByIsActiveTrueOrderBySortOrder()).thenReturn(List.of(checking, savings));
            accountTypeService.getAllActiveAccountTypes();

            when(accountTypeRepository.findByIsActiveTrueOrderBySortOrder()).thenReturn(List.of(checking));
            accountTypeService.delete(ACCOUNT_TYPE_SAVINGS);
            List<AccountTypeDto> afterDelete = accountTypeService.getAllActiveAccountTypes();

            assertEquals(1, afterDelete.size());
            verify(accountTypeRepository, times(2)).findByIsActiveTrueOrderBySortOrder();
        }
    }
}

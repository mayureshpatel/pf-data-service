package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AccountBalanceUpdateService Unit Tests")
class AccountBalanceUpdateServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountBalanceUpdateService accountBalanceUpdateService;

    private static final Long USER_ID = 1L;
    private static final Long ACCOUNT_ID = 10L;
    private static final String STARTING_BALANCE = "100.00";

    private Account createAccount(BigDecimal balance, Long version) {
        return Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(balance).version(version).build();
    }

    @Test
    @DisplayName("should apply the transform and update the balance on the first attempt when there's no conflict")
    void shouldSucceedOnFirstAttempt() {
        Account account = createAccount(new BigDecimal(STARTING_BALANCE), 1L);

        Account result = accountBalanceUpdateService.applyWithRetry(USER_ID, account, acc -> acc.toBuilder().currentBalance(new BigDecimal("150.00")).build());

        assertEquals(new BigDecimal("150.00"), result.getCurrentBalance());
        verify(accountRepository).updateBalance(USER_ID, ACCOUNT_ID, new BigDecimal("150.00"), 1L);
        verify(accountRepository, never()).findById(any());
    }

    @Test
    @DisplayName("bug regression: should retry, not fail outright, on a single optimistic-locking "
            + "conflict (PF-839, generalized by PF-854)")
    void shouldRetryAndSucceedAfterOptimisticLockingConflict() {
        Account staleAccount = createAccount(new BigDecimal(STARTING_BALANCE), 1L);
        Account refreshedAccount = createAccount(new BigDecimal("120.00"), 2L);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(refreshedAccount));
        when(accountRepository.updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong()))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(1);

        Account result = accountBalanceUpdateService.applyWithRetry(USER_ID, staleAccount,
                acc -> acc.toBuilder().currentBalance(acc.getCurrentBalance().add(BigDecimal.TEN)).build());

        assertEquals(new BigDecimal("130.00"), result.getCurrentBalance());
        verify(accountRepository, times(1)).findById(ACCOUNT_ID);
        verify(accountRepository).updateBalance(USER_ID, ACCOUNT_ID, new BigDecimal("110.00"), 1L);
        verify(accountRepository).updateBalance(USER_ID, ACCOUNT_ID, new BigDecimal("130.00"), 2L);
    }

    @Test
    @DisplayName("should throw OptimisticLockingFailureException if every retry attempt still conflicts")
    void shouldThrowAfterExhaustingRetries() {
        Account account = createAccount(new BigDecimal(STARTING_BALANCE), 1L);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong()))
                .thenThrow(new OptimisticLockingFailureException("conflict"));

        assertThrows(OptimisticLockingFailureException.class,
                () -> accountBalanceUpdateService.applyWithRetry(USER_ID, account, acc -> acc));
        verify(accountRepository, times(3)).updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong());
        verify(accountRepository, times(2)).findById(ACCOUNT_ID);
    }

    @Test
    @DisplayName("should throw ResourceNotFoundException if the account is gone by the time a retry re-fetches it")
    void shouldThrowIfAccountGoneOnRetryRefetch() {
        Account account = createAccount(new BigDecimal(STARTING_BALANCE), 1L);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(accountRepository.updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong()))
                .thenThrow(new OptimisticLockingFailureException("conflict"));

        assertThrows(ResourceNotFoundException.class,
                () -> accountBalanceUpdateService.applyWithRetry(USER_ID, account, acc -> acc));
        verify(accountRepository, times(1)).updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong());
    }
}

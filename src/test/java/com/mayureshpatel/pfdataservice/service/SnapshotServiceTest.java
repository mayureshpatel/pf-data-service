package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.account.AccountSnapshot;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.account.AccountSnapshotRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SnapshotService Unit Tests")
class SnapshotServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountSnapshotRepository snapshotRepository;
    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private SnapshotService snapshotService;

    private static final Long ACCOUNT_ID = 10L;
    private static final Long USER_ID = 1L;
    private static final String BALANCE = "1000.00";

    @Nested
    @DisplayName("createEndOfMonthSnapshot")
    class CreateEndOfMonthSnapshotTests {

        @Test
        @DisplayName("should create new snapshot when none exists and user owns account")
        void shouldCreateNewSnapshot() {
            LocalDate dateInMonth = LocalDate.of(2026, 3, 15);
            LocalDate endOfMonth = LocalDate.of(2026, 3, 31);
            Account account = Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal(BALANCE)).build();

            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.getNetFlowFromDate(eq(ACCOUNT_ID), eq(endOfMonth.plusDays(1)))).thenReturn(new BigDecimal("100.00"));
            when(snapshotRepository.findByAccountIdAndSnapshotDate(ACCOUNT_ID, endOfMonth)).thenReturn(Optional.empty());

            snapshotService.createEndOfMonthSnapshot(USER_ID, ACCOUNT_ID, dateInMonth);

            verify(snapshotRepository).insert(argThat(s ->
                    s.getBalance().compareTo(new BigDecimal("900.00")) == 0 &&
                            s.getSnapshotDate().equals(endOfMonth) &&
                            s.getAccount().getId().equals(ACCOUNT_ID)
            ));
        }

        @Test
        @DisplayName("should update existing snapshot when it already exists and user owns account")
        void shouldUpdateExistingSnapshot() {
            LocalDate dateInMonth = LocalDate.of(2026, 3, 15);
            LocalDate endOfMonth = LocalDate.of(2026, 3, 31);
            Account account = Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal(BALANCE)).build();
            AccountSnapshot existing = AccountSnapshot.builder().id(1L).balance(BigDecimal.ZERO).build();

            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.getNetFlowFromDate(eq(ACCOUNT_ID), eq(endOfMonth.plusDays(1)))).thenReturn(BigDecimal.ZERO);
            when(snapshotRepository.findByAccountIdAndSnapshotDate(ACCOUNT_ID, endOfMonth)).thenReturn(Optional.of(existing));

            snapshotService.createEndOfMonthSnapshot(USER_ID, ACCOUNT_ID, dateInMonth);

            verify(snapshotRepository).update(argThat(s ->
                    s.getId().equals(1L) &&
                            s.getBalance().compareTo(new BigDecimal(BALANCE)) == 0
            ));
        }

        @Test
        @DisplayName("should handle null net flow as zero")
        void shouldHandleNullNetFlow() {
            LocalDate dateInMonth = LocalDate.of(2026, 3, 15);
            Account account = Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal(BALANCE)).build();

            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.getNetFlowFromDate(anyLong(), any())).thenReturn(null);
            when(snapshotRepository.findByAccountIdAndSnapshotDate(anyLong(), any())).thenReturn(Optional.empty());

            snapshotService.createEndOfMonthSnapshot(USER_ID, ACCOUNT_ID, dateInMonth);

            verify(snapshotRepository).insert(argThat(s -> s.getBalance().compareTo(new BigDecimal(BALANCE)) == 0));
        }

        @Test
        @DisplayName("should throw IllegalArgumentException if account not found")
        void shouldThrowOnAccountNotFound() {
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

            assertThrows(IllegalArgumentException.class, () -> snapshotService.createEndOfMonthSnapshot(USER_ID, ACCOUNT_ID, LocalDate.now()));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if user does not own account")
        void shouldThrowOnAccessDenied() {
            Account account = Account.builder().id(ACCOUNT_ID).userId(99L).build();
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            assertThrows(AccessDeniedException.class, () -> snapshotService.createEndOfMonthSnapshot(USER_ID, ACCOUNT_ID, LocalDate.now()));
        }
    }

    @Nested
    @DisplayName("calculateEndOfMonthBalance (PF-304)")
    class CalculateEndOfMonthBalanceTests {

        @Test
        @DisplayName("should compute current balance minus net flow after the given date, without persisting anything")
        void shouldComputeWithoutPersisting() {
            LocalDate endOfMonth = LocalDate.of(2026, 3, 31);
            Account account = Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal(BALANCE)).build();
            when(transactionRepository.getNetFlowFromDate(ACCOUNT_ID, endOfMonth.plusDays(1))).thenReturn(new BigDecimal("100.00"));

            BigDecimal result = snapshotService.calculateEndOfMonthBalance(account, endOfMonth);

            assertEquals(0, result.compareTo(new BigDecimal("900.00")));
            verifyNoInteractions(snapshotRepository);
            verifyNoInteractions(accountRepository);
        }

        @Test
        @DisplayName("bug regression: should count the last day of the month as inside the month by asking for the flow "
                + "from the first day of the next month (PF-895)")
        void shouldCountLastDayInsideTheMonth() {
            LocalDate endOfMonth = LocalDate.of(2026, 3, 31);
            LocalDate firstDayOfNextMonth = LocalDate.of(2026, 4, 1);
            Account account = Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal(BALANCE)).build();
            when(transactionRepository.getNetFlowFromDate(ACCOUNT_ID, firstDayOfNextMonth)).thenReturn(new BigDecimal("100.00"));

            BigDecimal result = snapshotService.calculateEndOfMonthBalance(account, endOfMonth);

            assertEquals(0, result.compareTo(new BigDecimal("900.00")));
            verify(transactionRepository).getNetFlowFromDate(ACCOUNT_ID, firstDayOfNextMonth);
        }

        @Test
        @DisplayName("should treat a null net flow as zero")
        void shouldHandleNullNetFlow() {
            LocalDate endOfMonth = LocalDate.of(2026, 3, 31);
            Account account = Account.builder().id(ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal(BALANCE)).build();
            when(transactionRepository.getNetFlowFromDate(ACCOUNT_ID, endOfMonth.plusDays(1))).thenReturn(null);

            BigDecimal result = snapshotService.calculateEndOfMonthBalance(account, endOfMonth);

            assertEquals(0, result.compareTo(new BigDecimal(BALANCE)));
        }
    }
}

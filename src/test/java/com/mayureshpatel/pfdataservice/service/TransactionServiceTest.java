package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.transaction.CategoryTransactionsDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransferSuggestionDto;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification;
import com.mayureshpatel.pfdataservice.service.categorization.TransactionCategorizer;
import com.mayureshpatel.pfdataservice.service.transfer.TransferMatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TransactionService Unit Tests")
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private TransactionCategorizer categorizer;
    @Mock
    private CategoryRuleRepository categoryRuleRepository;
    @Mock
    private TransferMatcher transferMatcher;
    @Mock
    private MerchantService merchantService;
    @Mock
    private AccountBalanceUpdateService accountBalanceUpdateService;

    @InjectMocks
    private TransactionService transactionService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        lenient().when(accountBalanceUpdateService.applyWithRetry(any(), any(), any()))
                .thenAnswer(invocation -> {
                    Account account = invocation.getArgument(1);
                    UnaryOperator<Account> transform = invocation.getArgument(2);
                    return transform.apply(account);
                });
    }

    private static final Long USER_ID = 1L;
    private static final Long ACCOUNT_ID = 10L;
    private static final Long NEW_ACCOUNT_ID = 11L;
    private static final Long TRANSACTION_ID = 100L;
    private static final String TYPE_INCOME = "INCOME";
    private static final String DESCRIPTION_COSTCO = "Costco Wholesale #123";
    private static final String CATEGORY_NAME_GROCERIES = "Groceries";

    private Account createMockAccount(Long uid) {
        return Account.builder().id(ACCOUNT_ID).userId(uid).currentBalance(new BigDecimal("1000.00")).version(1L).build();
    }

    @Nested
    @DisplayName("findPotentialTransfers")
    class FindPotentialTransfersTests {
        @Test
        @DisplayName("should return transfer matches from matcher")
        void shouldReturnMatches() {
            when(transactionRepository.findRecentNonTransferTransactions(eq(USER_ID), any())).thenReturn(List.of());
            when(transferMatcher.findMatches(anyList())).thenReturn(List.of(new TransferSuggestionDto(null, null, 0.9)));

            List<TransferSuggestionDto> result = transactionService.findPotentialTransfers(USER_ID);

            assertEquals(1, result.size());
            verify(transferMatcher).findMatches(anyList());
        }
    }

    @Nested
    @DisplayName("markAsTransfer")
    class MarkAsTransferTests {
        @Test
        @DisplayName("should convert INCOME to TRANSFER_IN and update account balance")
        void shouldMarkCorrectly() {
            Account account = createMockAccount(USER_ID);
            Transaction t1 = Transaction.builder().id(1L).type(TransactionType.INCOME).amount(BigDecimal.TEN).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t1));

            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            transactionService.markAsTransfer(USER_ID, List.of(1L));

            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list -> list.get(0).getType() == TransactionType.TRANSFER_IN));
            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());
        }

        @Test
        @DisplayName("should convert EXPENSE to TRANSFER_OUT")
        void shouldMarkExpenseCorrectly() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(TransactionType.EXPENSE).amount(BigDecimal.ONE).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));

            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            transactionService.markAsTransfer(USER_ID, List.of(1L));

            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list -> list.get(0).getType() == TransactionType.TRANSFER_OUT));
        }

        @Test
        @DisplayName("should convert REFUND to TRANSFER_IN so the money stays incoming (PF-1039)")
        void shouldMarkRefundAsTransferIn() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(TransactionType.REFUND).amount(BigDecimal.ONE).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            transactionService.markAsTransfer(USER_ID, List.of(1L));

            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list -> list.get(0).getType() == TransactionType.TRANSFER_IN));
        }

        @ParameterizedTest
        @EnumSource(value = TransactionType.class, names = {"CONTRIBUTION", "EMPLOYER_CONTRIBUTION", "EARNINGS"})
        @DisplayName("should reject contribution/earnings rows, which are never transfers, and change nothing")
        void shouldRejectContributionTypes(TransactionType type) {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(type).amount(BigDecimal.TEN).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> transactionService.markAsTransfer(USER_ID, List.of(1L)));

            assertTrue(ex.getMessage().contains("cannot be marked as a transfer"));
            verify(transactionRepository, never()).updateAll(any(), any());
            verify(accountBalanceUpdateService, never()).applyWithRetry(any(), any(), any());
        }

        @Test
        @DisplayName("should throw AccessDeniedException if user does not own transaction")
        void shouldThrowOnAccessDenied() {
            Account otherAccount = createMockAccount(999L);
            Transaction t = Transaction.builder().id(1L).account(otherAccount).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));

            assertThrows(AccessDeniedException.class, () -> transactionService.markAsTransfer(USER_ID, List.of(1L)));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if the transaction's account no longer "
                + "exists (PF-818) -- representative for this exact defensive shape, also shared "
                + "unchanged by unmarkAsTransfer and backfillTransferTypes; see PF-818 resolution")
        void shouldThrowOnAccountNotFound() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(TransactionType.INCOME).amount(BigDecimal.TEN).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> transactionService.markAsTransfer(USER_ID, List.of(1L)));
            verify(transactionRepository, never()).updateAll(any(), any());
        }

        @Test
        @DisplayName("PF-854 AC: a mid-batch conflict-then-retry on one transaction's account "
                + "update doesn't disturb any other transaction in the same batch -- uses the "
                + "REAL AccountBalanceUpdateService (not the class-level mock) so the retry "
                + "genuinely runs inside markAsTransfer's own loop, not simulated. Representative "
                + "for all 4 multi-transaction loop sites (markAsTransfer, unmarkAsTransfer, "
                + "backfillTransferTypes, deleteTransactions): each iteration re-fetches its own "
                + "account fresh from the repository and carries no state forward from prior "
                + "iterations, so an internal retry on iteration N is invisible to iterations "
                + "before or after it by construction, not by coincidence")
        void shouldRetryMidBatchWithoutDisturbingOtherTransactions() {
            AccountBalanceUpdateService realAccountBalanceUpdateService = new AccountBalanceUpdateService(accountRepository);
            TransactionService serviceUnderTest = new TransactionService(
                    transactionRepository, accountRepository, categoryRepository, categorizer,
                    categoryRuleRepository, transferMatcher, merchantService, realAccountBalanceUpdateService);

            Account account1 = createMockAccount(USER_ID);
            Account account2 = Account.builder().id(NEW_ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal("500.00")).version(1L).build();
            Transaction t1 = Transaction.builder().id(1L).type(TransactionType.INCOME).amount(BigDecimal.TEN).account(account1).build();
            Transaction t2 = Transaction.builder().id(2L).type(TransactionType.INCOME).amount(BigDecimal.TEN).account(account2).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t1, t2));

            Account account1Refreshed = account1.toBuilder().version(2L).build();
            when(accountRepository.findById(ACCOUNT_ID))
                    .thenReturn(Optional.of(account1))
                    .thenReturn(Optional.of(account1Refreshed));
            when(accountRepository.findById(NEW_ACCOUNT_ID)).thenReturn(Optional.of(account2));

            when(accountRepository.updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong()))
                    .thenThrow(new OptimisticLockingFailureException("conflict"))
                    .thenReturn(1);
            when(accountRepository.updateBalance(eq(USER_ID), eq(NEW_ACCOUNT_ID), any(BigDecimal.class), anyLong()))
                    .thenReturn(1);

            serviceUnderTest.markAsTransfer(USER_ID, List.of(1L, 2L));

            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list -> list.size() == 2
                    && list.stream().allMatch(t -> t.getType() == TransactionType.TRANSFER_IN)));
            verify(accountRepository, times(2)).updateBalance(eq(USER_ID), eq(ACCOUNT_ID), any(BigDecimal.class), anyLong());
            verify(accountRepository, times(1)).updateBalance(eq(USER_ID), eq(NEW_ACCOUNT_ID), any(BigDecimal.class), anyLong());
            verify(accountRepository, times(2)).findById(ACCOUNT_ID);
            verify(accountRepository, times(1)).findById(NEW_ACCOUNT_ID);
        }
    }

    @Nested
    @DisplayName("unmarkAsTransfer (PF-831)")
    class UnmarkAsTransferTests {
        @Test
        @DisplayName("should convert TRANSFER_IN back to INCOME")
        void shouldUnmarkTransferInCorrectly() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(TransactionType.TRANSFER_IN).amount(BigDecimal.TEN).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            transactionService.unmarkAsTransfer(USER_ID, List.of(1L));

            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list -> list.get(0).getType() == TransactionType.INCOME));
            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());
        }

        @Test
        @DisplayName("PF-858: the balance transform should genuinely reclassify without moving "
                + "money -- TRANSFER_IN and INCOME have the same netChange sign, so undoing the "
                + "old type and applying the new one nets to the SAME starting balance; capturing "
                + "and applying the real transform (rather than trusting applyWithRetry was called "
                + "with some transform) proves it isn't null and computes this correctly")
        void shouldComputeCorrectBalanceWhenUnmarkingTransferIn() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(TransactionType.TRANSFER_IN).amount(BigDecimal.TEN).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.unmarkAsTransfer(USER_ID, List.of(1L));

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), transformCaptor.capture());
            Account result = transformCaptor.getValue().apply(account);
            assertNotNull(result);
            assertEquals(0, new BigDecimal("1000.00").compareTo(result.getCurrentBalance()));
        }

        @Test
        @DisplayName("should convert TRANSFER_OUT back to EXPENSE")
        void shouldUnmarkTransferOutCorrectly() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).type(TransactionType.TRANSFER_OUT).amount(BigDecimal.ONE).account(account).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            transactionService.unmarkAsTransfer(USER_ID, List.of(1L));

            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list -> list.get(0).getType() == TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if user does not own transaction")
        void shouldThrowOnAccessDenied() {
            Account otherAccount = createMockAccount(999L);
            Transaction t = Transaction.builder().id(1L).account(otherAccount).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));

            assertThrows(AccessDeniedException.class, () -> transactionService.unmarkAsTransfer(USER_ID, List.of(1L)));
        }
    }

    @Nested
    @DisplayName("backfillTransferTypes (PF-848)")
    class BackfillTransferTypesTests {
        @Test
        @DisplayName("should correct every TRANSFER_IN row on a credit-card account to INCOME")
        void shouldCorrectMisTypedRows() {
            Account account = createMockAccount(USER_ID);
            Transaction misTyped1 = Transaction.builder().id(1L).type(TransactionType.TRANSFER_IN).amount(BigDecimal.TEN).account(account).build();
            Transaction misTyped2 = Transaction.builder().id(2L).type(TransactionType.TRANSFER_IN).amount(BigDecimal.ONE).account(account).build();
            when(transactionRepository.findTransferInOnCreditCardAccounts(USER_ID)).thenReturn(List.of(misTyped1, misTyped2));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            int corrected = transactionService.backfillTransferTypes(USER_ID);

            assertEquals(2, corrected);
            verify(transactionRepository).updateAll(eq(USER_ID), argThat(list ->
                    list.size() == 2 && list.stream().allMatch(t -> t.getType() == TransactionType.INCOME)));
        }

        @Test
        @DisplayName("PF-858: the balance transform should genuinely reclassify without moving "
                + "money -- same reasoning as unmarkAsTransfer's equivalent test: TRANSFER_IN and "
                + "INCOME share the same netChange sign, so undo-then-apply nets to the starting "
                + "balance")
        void shouldComputeCorrectBalanceWhenCorrectingMisTypedRow() {
            Account account = createMockAccount(USER_ID);
            Transaction misTyped = Transaction.builder().id(1L).type(TransactionType.TRANSFER_IN).amount(BigDecimal.TEN).account(account).build();
            when(transactionRepository.findTransferInOnCreditCardAccounts(USER_ID)).thenReturn(List.of(misTyped));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.backfillTransferTypes(USER_ID);

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), transformCaptor.capture());
            Account result = transformCaptor.getValue().apply(account);
            assertNotNull(result);
            assertEquals(0, new BigDecimal("1000.00").compareTo(result.getCurrentBalance()));
        }

        @Test
        @DisplayName("should not call updateAll when nothing needs correcting")
        void shouldNoOpWhenNothingToFix() {
            when(transactionRepository.findTransferInOnCreditCardAccounts(USER_ID)).thenReturn(List.of());

            int corrected = transactionService.backfillTransferTypes(USER_ID);

            assertEquals(0, corrected);
            verify(transactionRepository, never()).updateAll(any(), any());
        }
    }

    @Nested
    @DisplayName("getTransactions")
    class GetTransactionsTests {
        @Test
        @DisplayName("should return paginated DTOs")
        void shouldReturnPage() {
            Page<Transaction> page = new PageImpl<>(List.of(Transaction.builder().id(1L).build()));
            when(transactionRepository.findAll(any(), any(Pageable.class))).thenReturn(page);

            Page<TransactionDto> result = transactionService.getTransactions(USER_ID, TransactionType.INCOME, PageRequest.of(0, 10));

            assertEquals(1, result.getContent().size());
            assertEquals(1L, result.getContent().get(0).id());
        }

        @Test
        @DisplayName("should return paginated DTOs with full filter")
        void shouldReturnPageWithFullFilter() {
            Page<Transaction> page = new PageImpl<>(List.of());
            when(transactionRepository.findAll(any(), any(Pageable.class))).thenReturn(page);
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    10L, TransactionType.EXPENSE, "Desc", "Cat", "Vendor", BigDecimal.ONE, BigDecimal.TEN, LocalDate.now(), LocalDate.now(), null
            );

            Page<TransactionDto> result = transactionService.getTransactions(USER_ID, filter, PageRequest.of(0, 10));

            assertNotNull(result);
            verify(transactionRepository).findAll(any(), any(Pageable.class));
        }
    }

    @Nested
    @DisplayName("deleteTransactions")
    class DeleteTransactionsTests {
        @Test
        @DisplayName("should return early if IDs list is null or empty")
        void shouldReturnEarly() {
            transactionService.deleteTransactions(USER_ID, null);
            transactionService.deleteTransactions(USER_ID, Collections.emptyList());
            verify(transactionRepository, never()).findAllById(eq(USER_ID), any());
        }

        @Test
        @DisplayName("should delete transactions and update balance if owned")
        void shouldDelete() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).account(account).amount(BigDecimal.TEN).type(TransactionType.INCOME).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));

            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            transactionService.deleteTransactions(USER_ID, List.of(1L));

            verify(transactionRepository).deleteAll(eq(USER_ID), anyList());
            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());
        }

        @Test
        @DisplayName("PF-858: the balance transform should genuinely reverse the deleted "
                + "transaction's effect -- capturing and applying the real transform proves it "
                + "isn't null and subtracts the right amount, not just that applyWithRetry was "
                + "called with some transform")
        void shouldComputeCorrectBalanceWhenDeleting() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).account(account).amount(BigDecimal.TEN).type(TransactionType.INCOME).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.deleteTransactions(USER_ID, List.of(1L));

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), transformCaptor.capture());
            Account result = transformCaptor.getValue().apply(account);
            assertNotNull(result);
            assertEquals(0, new BigDecimal("990.00").compareTo(result.getCurrentBalance()));
        }

        @Test
        @DisplayName("PF-1014: rows on one account are undone in a single balance update per account, "
                + "and all rows are deleted in one call")
        void shouldUpdateEachAccountBalanceOnce() {
            Account account = createMockAccount(USER_ID);
            Account other = Account.builder().id(NEW_ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal("500.00")).version(1L).build();
            Transaction t1 = Transaction.builder().id(1L).account(account).amount(BigDecimal.TEN).type(TransactionType.EXPENSE).build();
            Transaction t2 = Transaction.builder().id(2L).account(account).amount(new BigDecimal("15.00")).type(TransactionType.EXPENSE).build();
            Transaction t3 = Transaction.builder().id(3L).account(other).amount(new BigDecimal("20.00")).type(TransactionType.INCOME).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t1, t2, t3));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(accountRepository.findById(NEW_ACCOUNT_ID)).thenReturn(Optional.of(other));
            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> accountTransform = ArgumentCaptor.forClass(UnaryOperator.class);
            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> otherTransform = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.deleteTransactions(USER_ID, List.of(1L, 2L, 3L));

            verify(accountRepository, times(1)).findById(ACCOUNT_ID);
            verify(accountRepository, times(1)).findById(NEW_ACCOUNT_ID);
            verify(accountBalanceUpdateService, times(1)).applyWithRetry(eq(USER_ID), eq(account), accountTransform.capture());
            verify(accountBalanceUpdateService, times(1)).applyWithRetry(eq(USER_ID), eq(other), otherTransform.capture());
            assertEquals(0, new BigDecimal("1025.00").compareTo(accountTransform.getValue().apply(account).getCurrentBalance()));
            assertEquals(0, new BigDecimal("480.00").compareTo(otherTransform.getValue().apply(other).getCurrentBalance()));
            verify(transactionRepository, times(1)).deleteAll(USER_ID, List.of(t1, t2, t3));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if any transaction is not owned")
        void shouldThrowOnMismatchedOwner() {
            Account account = createMockAccount(USER_ID);
            Account other = createMockAccount(999L);
            Transaction t1 = Transaction.builder().id(1L).account(account).build();
            Transaction t2 = Transaction.builder().id(2L).account(other).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t1, t2));

            assertThrows(AccessDeniedException.class, () -> transactionService.deleteTransactions(USER_ID, List.of(1L, 2L)));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if the transaction's account no longer "
                + "exists (PF-818)")
        void shouldThrowOnAccountNotFound() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(1L).account(account).amount(BigDecimal.TEN).type(TransactionType.INCOME).build();
            when(transactionRepository.findAllById(eq(USER_ID), anyList())).thenReturn(List.of(t));
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> transactionService.deleteTransactions(USER_ID, List.of(1L)));
            verify(transactionRepository, never()).deleteAll(any(), any());
        }
    }

    @Nested
    @DisplayName("createTransaction")
    class CreateTransactionTests {

        @Test
        @DisplayName("PF-936: should reject the filter-only TRANSFER type, storing nothing")
        void shouldRejectPlainTransferType() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type("TRANSFER")
                    .transactionDate(OffsetDateTime.now())
                    .description("Test Description")
                    .build();

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> transactionService.createTransaction(USER_ID, request));

            assertTrue(ex.getMessage().contains("TRANSFER_IN") && ex.getMessage().contains("TRANSFER_OUT"));
            verify(transactionRepository, never()).insert(any(Transaction.class));
            verify(accountBalanceUpdateService, never()).applyWithRetry(any(), any(), any());
        }

        @Test
        @DisplayName("PF-936: should still accept the stored transfer legs")
        void shouldAcceptTransferLegs() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);
            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type("TRANSFER_OUT")
                    .transactionDate(OffsetDateTime.now())
                    .description("Test Description")
                    .build();

            int result = transactionService.createTransaction(USER_ID, request);

            assertEquals(1, result);
        }
        @Test
        @DisplayName("should create and apply transaction to account balance")
        void shouldCreate() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .transactionDate(OffsetDateTime.now())
                    .description("Test Description")
                    .categoryId(5L)
                    .build();

            Category subCategory = Category.builder().id(5L).parentId(1L).userId(USER_ID).build();
            when(categoryRepository.findById(5L)).thenReturn(Optional.of(subCategory));
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            int result = transactionService.createTransaction(USER_ID, request);

            assertEquals(1, result);
            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());
            verify(transactionRepository).insert(any(Transaction.class));
        }

        @Test
        @DisplayName("PF-858: the balance transform should genuinely apply the new transaction's "
                + "effect -- capturing and applying the real transform proves it isn't null and "
                + "adds the right amount, not just that applyWithRetry was called with some "
                + "transform")
        void shouldComputeCorrectBalanceWhenCreating() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).amount(BigDecimal.TEN).type(TYPE_INCOME).description("Test").build();
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.createTransaction(USER_ID, request);

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), transformCaptor.capture());
            Account result = transformCaptor.getValue().apply(account);
            assertNotNull(result);
            assertEquals(0, new BigDecimal("1010.00").compareTo(result.getCurrentBalance()));
        }

        @Test
        @DisplayName("should propagate OptimisticLockingFailureException if the balance update "
                + "conflicts (PF-854) -- the retry mechanics themselves (retry-then-succeed, "
                + "bounded give-up, account-gone-on-retry-refetch) moved to "
                + "AccountBalanceUpdateServiceTest along with the retry loop itself; this only "
                + "confirms createTransaction doesn't insert the transaction when the balance "
                + "update it depends on ultimately fails")
        void shouldPropagateOptimisticLockingFailure() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            doThrow(new OptimisticLockingFailureException("conflict"))
                    .when(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .description("Test")
                    .build();

            assertThrows(OptimisticLockingFailureException.class, () -> transactionService.createTransaction(USER_ID, request));
            verify(transactionRepository, never()).insert(any(Transaction.class));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if account not found")
        void shouldThrowOnAccountNotFound() {
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());
            TransactionCreateRequest request = TransactionCreateRequest.builder().accountId(ACCOUNT_ID).build();

            assertThrows(ResourceNotFoundException.class, () -> transactionService.createTransaction(USER_ID, request));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if the requested category doesn't "
                + "exist (PF-818)")
        void shouldThrowOnCategoryNotFound() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(categoryRepository.findById(5L)).thenReturn(Optional.empty());

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).amount(BigDecimal.TEN).type(TYPE_INCOME).categoryId(5L).build();

            assertThrows(ResourceNotFoundException.class, () -> transactionService.createTransaction(USER_ID, request));
            verify(transactionRepository, never()).insert(any(Transaction.class));
        }

        @Test
        @DisplayName("should guess category if none provided")
        void shouldGuessCategory() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(categoryRuleRepository.findByUserId(USER_ID)).thenReturn(List.of());
            Category cat = Category.builder().id(10L).build();
            when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(cat));
            when(categorizer.guessCategory(any(), anyList(), anyList())).thenReturn(10L);
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).type(TYPE_INCOME).description("Guess Me").build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t -> ((Transaction) t).getCategory().getId().equals(10L)));
        }

        @Test
        @DisplayName("bug regression: should use the explicitly provided merchantId instead of "
                + "always auto-deriving from the description (PF-395) -- the frontend's merchant "
                + "picker already resolves a real Merchant before submitting, so silently "
                + "overriding it made every merchant selection in the create form a no-op")
        void shouldUseExplicitMerchantIdWhenProvided() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .transactionDate(OffsetDateTime.now())
                    .description(DESCRIPTION_COSTCO)
                    .merchantId(9999L)
                    .build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t -> ((Transaction) t).getMerchant().getId().equals(9999L)));
        }

        @Test
        @DisplayName("PF-845: should auto-capture a description->merchant link when an explicit "
                + "merchantId and a non-blank description are both present")
        void shouldRecordDescriptionLinkWhenMerchantAssigned() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .transactionDate(OffsetDateTime.now())
                    .description(DESCRIPTION_COSTCO)
                    .merchantId(9999L)
                    .build();

            transactionService.createTransaction(USER_ID, request);

            verify(merchantService).recordDescriptionLink(USER_ID, 9999L, DESCRIPTION_COSTCO);
        }

        @Test
        @DisplayName("PF-845: should never call recordDescriptionLink when no merchant is assigned")
        void shouldNotRecordDescriptionLinkWhenNoMerchant() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .transactionDate(OffsetDateTime.now())
                    .description("No merchant assigned")
                    .build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t -> ((Transaction) t).getMerchant() == null));
            verify(merchantService, never()).recordDescriptionLink(anyLong(), anyLong(), anyString());
        }

        @Test
        @DisplayName("should leave the transaction uncategorized when a merchant is set but no rule matches")
        void shouldStayUncategorizedWhenMerchantSetAndNoRuleMatches() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(categoryRuleRepository.findByUserId(USER_ID)).thenReturn(List.of());
            when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of());
            when(categorizer.guessCategory(any(), anyList(), anyList())).thenReturn(-1L);
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).type(TYPE_INCOME).description("Has Merchant").merchantId(5L).build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t ->
                    ((Transaction) t).getCategory() == null && ((Transaction) t).getMerchant() != null));
        }

        @Test
        @DisplayName("should handle category guessing when ID is null or zero")
        void shouldHandleGuessedCategoryNullOrZero() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(categoryRuleRepository.findByUserId(USER_ID)).thenReturn(List.of());
            when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of());

            when(categorizer.guessCategory(any(), anyList(), anyList())).thenReturn(null);
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).type(TYPE_INCOME).description("No Category").build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t -> ((Transaction) t).getCategory() == null));
        }

        @Test
        @DisplayName("PF-856: should treat a guessed category id of exactly 0 the same as -1 "
                + "(leaves the transaction uncategorized), proving the resolveCategory > 0 "
                + "boundary is correct -- TransactionCategorizer's own contract documents 0 (not "
                + "just its real -1 sentinel) as a value callers must handle, even though the "
                + "current implementation never actually produces it. userCategories deliberately "
                + "includes a (synthetic, unrealistic for a real auto-increment id, but necessary "
                + "to prove the boundary) category whose id is literally 0 -- a >= 0 mutant would "
                + "wrongly enter the branch and find it, a correct > 0 check never does")
        void shouldTreatGuessedCategoryZeroSameAsNoMatch() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(categoryRuleRepository.findByUserId(USER_ID)).thenReturn(List.of());
            Category zeroIdCategory = Category.builder().id(0L).name("Should Never Match").build();
            when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(zeroIdCategory));
            when(categorizer.guessCategory(any(), anyList(), anyList())).thenReturn(0L);
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).type(TYPE_INCOME).description("Zero Category").build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t -> ((Transaction) t).getCategory() == null));
        }

        @Test
        @DisplayName("PF-856: should select the guessed category by matching its id, not just "
                + "return the first candidate regardless -- userCategories deliberately has more "
                + "than one entry, and the guessed id is the SECOND one's, so a mutant that always "
                + "picks the first would fail this")
        void shouldSelectGuessedCategoryByIdAmongMultiple() {
            Account account = createMockAccount(USER_ID);
            when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
            when(categoryRuleRepository.findByUserId(USER_ID)).thenReturn(List.of());
            Category first = Category.builder().id(10L).name(CATEGORY_NAME_GROCERIES).build();
            Category second = Category.builder().id(20L).name("Dining").build();
            when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(first, second));
            when(categorizer.guessCategory(any(), anyList(), anyList())).thenReturn(20L);
            when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);

            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(ACCOUNT_ID).type(TYPE_INCOME).description("Guess Second").build();

            transactionService.createTransaction(USER_ID, request);

            verify(transactionRepository).insert((Transaction) argThat(t -> ((Transaction) t).getCategory().getId().equals(20L)));
        }
    }

    @Nested
    @DisplayName("updateTransactionsBulk (PF-818)")
    class UpdateTransactionsBulkTests {
        @Test
        @DisplayName("should return 0 without error for a null or empty request list")
        void shouldReturnZeroForNullOrEmpty() {
            assertEquals(0, transactionService.updateTransactionsBulk(USER_ID, null));
            assertEquals(0, transactionService.updateTransactionsBulk(USER_ID, Collections.emptyList()));
            verify(transactionRepository, never()).findById(anyLong(), anyLong());
        }

        @Test
        @DisplayName("should sum each request's own result rather than just reflecting a single "
                + "element -- two requests each updating exactly 1 row must sum to 2, a total only "
                + "reachable by genuinely aggregating, not e.g. returning the last result or the "
                + "element count")
        void shouldAggregateMultipleRequests() {
            Account account = createMockAccount(USER_ID);
            Long secondTransactionId = TRANSACTION_ID + 1;
            Transaction first = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.ONE).type(TransactionType.EXPENSE).build();
            Transaction second = Transaction.builder().id(secondTransactionId).account(account).amount(BigDecimal.ONE).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(first));
            when(transactionRepository.findById(secondTransactionId, USER_ID)).thenReturn(Optional.of(second));
            when(transactionRepository.update(eq(USER_ID), any(Transaction.class))).thenReturn(1);

            TransactionUpdateRequest req1 = TransactionUpdateRequest.builder().id(TRANSACTION_ID).accountId(ACCOUNT_ID).amount(BigDecimal.TEN).type(TYPE_INCOME).build();
            TransactionUpdateRequest req2 = TransactionUpdateRequest.builder().id(secondTransactionId).accountId(ACCOUNT_ID).amount(BigDecimal.TEN).type(TYPE_INCOME).build();

            Integer result = transactionService.updateTransactionsBulk(USER_ID, List.of(req1, req2));

            assertEquals(2, result);
            verify(transactionRepository, times(2)).update(eq(USER_ID), any(Transaction.class));
        }
    }

    @Nested
    @DisplayName("updateTransaction")
    class UpdateTransactionTests {

        @Test
        @DisplayName("PF-936: should reject changing a transaction to the filter-only TRANSFER type, storing nothing")
        void shouldRejectPlainTransferType() {
            Account account = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.ONE).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));
            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type("TRANSFER")
                    .description("Updated Description")
                    .build();

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> transactionService.updateTransaction(USER_ID, request));

            assertTrue(ex.getMessage().contains("TRANSFER_IN") && ex.getMessage().contains("TRANSFER_OUT"));
            verify(transactionRepository, never()).update(any(), any(Transaction.class));
        }
        @Test
        @DisplayName("should update transaction and update account balance")
        void shouldUpdate() {
            Account account = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.ONE).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .description("Updated Description")
                    .build();

            when(transactionRepository.update(eq(USER_ID), any(Transaction.class))).thenReturn(1);

            int result = transactionService.updateTransaction(USER_ID, request);

            assertEquals(1, result);
            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());
            verify(transactionRepository).update(eq(USER_ID), (Transaction) argThat(t -> ((Transaction) t).getAmount().equals(BigDecimal.TEN)));
        }

        @Test
        @DisplayName("PF-858: the same-account balance transform should genuinely undo the old "
                + "effect and apply the new one -- capturing and applying the real transform "
                + "proves it isn't null and nets to the right value (undo a $1 EXPENSE, apply a "
                + "$10 INCOME: 1000 -> 1001 -> 1011), not just that applyWithRetry was called with "
                + "some transform. Distinct from PF-854's own shouldUpdateAccountWhenChanged test, "
                + "which covers the CROSS-account branch, not this same-account one")
        void shouldComputeCorrectBalanceWhenUpdatingSameAccount() {
            Account account = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.ONE).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID).accountId(ACCOUNT_ID).amount(BigDecimal.TEN).type(TYPE_INCOME).description("Updated").build();
            when(transactionRepository.update(eq(USER_ID), any(Transaction.class))).thenReturn(1);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.updateTransaction(USER_ID, request);

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), transformCaptor.capture());
            Account result = transformCaptor.getValue().apply(account);
            assertNotNull(result);
            assertEquals(0, new BigDecimal("1011.00").compareTo(result.getCurrentBalance()));
        }

        @Test
        @DisplayName("should move a transaction to a different account and update both balances (PF-194)")
        void shouldUpdateAccountWhenChanged() {
            Account oldAccount = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(oldAccount).amount(BigDecimal.TEN).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));

            Account newAccount = Account.builder().id(NEW_ACCOUNT_ID).userId(USER_ID).currentBalance(new BigDecimal("500.00")).version(1L).build();
            when(accountRepository.findById(NEW_ACCOUNT_ID)).thenReturn(Optional.of(newAccount));

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(NEW_ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type("EXPENSE")
                    .description("Moved transaction")
                    .build();

            when(transactionRepository.update(eq(USER_ID), any(Transaction.class))).thenReturn(1);

            int result = transactionService.updateTransaction(USER_ID, request);

            assertEquals(1, result);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);
            verify(accountBalanceUpdateService, times(2)).applyWithRetry(eq(USER_ID), any(Account.class), transformCaptor.capture());
            List<UnaryOperator<Account>> transforms = transformCaptor.getAllValues();

            assertEquals(new BigDecimal("1010.00"), transforms.get(0).apply(oldAccount).getCurrentBalance());
            assertEquals(new BigDecimal("490.00"), transforms.get(1).apply(newAccount).getCurrentBalance());
            verify(transactionRepository).update(eq(USER_ID), (Transaction) argThat(t -> ((Transaction) t).getAccount().getId().equals(NEW_ACCOUNT_ID)));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if the target account doesn't exist (PF-194)")
        void shouldThrowOnTargetAccountNotFound() {
            Account oldAccount = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(oldAccount).amount(BigDecimal.TEN).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));
            when(accountRepository.findById(NEW_ACCOUNT_ID)).thenReturn(Optional.empty());

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(NEW_ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type("EXPENSE")
                    .description("Moved transaction")
                    .build();

            assertThrows(ResourceNotFoundException.class, () -> transactionService.updateTransaction(USER_ID, request));
            verify(transactionRepository, never()).update(anyLong(), any(Transaction.class));
        }

        @Test
        @DisplayName("bug regression: should use the explicitly provided merchantId instead of "
                + "always auto-deriving from the description (PF-395) -- confirmed live via the "
                + "new bulk-edit dialog's Reassign Merchant field: picking a real, different "
                + "merchant had zero effect, since this path always silently re-derived one from "
                + "the (unchanged) description instead of honoring the request's own merchantId")
        void shouldUseExplicitMerchantIdWhenProvided() {
            Account account = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.ONE).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));
            when(transactionRepository.update(eq(USER_ID), any(Transaction.class))).thenReturn(1);

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type(TYPE_INCOME)
                    .description(DESCRIPTION_COSTCO)
                    .merchantId(9999L)
                    .build();

            transactionService.updateTransaction(USER_ID, request);

            verify(transactionRepository).update(eq(USER_ID), (Transaction) argThat(t -> ((Transaction) t).getMerchant().getId().equals(9999L)));
            verify(merchantService).recordDescriptionLink(USER_ID, 9999L, DESCRIPTION_COSTCO);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if the transaction itself doesn't "
                + "exist (PF-818) -- distinct from the already-covered target-account-not-found "
                + "case above: this is the earlier lookup, for the transaction being updated")
        void shouldThrowOnTransactionNotFound() {
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.empty());

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID).accountId(ACCOUNT_ID).amount(BigDecimal.TEN).type(TYPE_INCOME).build();

            assertThrows(ResourceNotFoundException.class, () -> transactionService.updateTransaction(USER_ID, request));
            verify(accountBalanceUpdateService, never()).applyWithRetry(any(), any(), any());
        }

        @Test
        @DisplayName("should throw AccessDeniedException if the target account belongs to a different user (PF-194)")
        void shouldThrowOnTargetAccountNotOwned() {
            Account oldAccount = createMockAccount(USER_ID);
            Transaction original = Transaction.builder().id(TRANSACTION_ID).account(oldAccount).amount(BigDecimal.TEN).type(TransactionType.EXPENSE).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(original));

            Account othersAccount = Account.builder().id(NEW_ACCOUNT_ID).userId(999L).currentBalance(BigDecimal.ZERO).version(1L).build();
            when(accountRepository.findById(NEW_ACCOUNT_ID)).thenReturn(Optional.of(othersAccount));

            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(NEW_ACCOUNT_ID)
                    .amount(BigDecimal.TEN)
                    .type("EXPENSE")
                    .description("Moved transaction")
                    .build();

            assertThrows(AccessDeniedException.class, () -> transactionService.updateTransaction(USER_ID, request));
            verify(transactionRepository, never()).update(anyLong(), any(Transaction.class));
        }
    }

    @Nested
    @DisplayName("deleteTransaction")
    class DeleteTransactionTests {
        @Test
        @DisplayName("should delete and reverse transaction from account balance")
        void shouldDelete() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.TEN).type(TransactionType.INCOME).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(t));

            transactionService.deleteTransaction(USER_ID, TRANSACTION_ID);

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), any());
            verify(transactionRepository).deleteById(TRANSACTION_ID, USER_ID);
        }

        @Test
        @DisplayName("PF-858: the balance transform should genuinely reverse the deleted "
                + "transaction's effect -- capturing and applying the real transform proves it "
                + "isn't null and subtracts the right amount, not just that applyWithRetry was "
                + "called with some transform")
        void shouldComputeCorrectBalanceWhenDeleting() {
            Account account = createMockAccount(USER_ID);
            Transaction t = Transaction.builder().id(TRANSACTION_ID).account(account).amount(BigDecimal.TEN).type(TransactionType.INCOME).build();
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.of(t));

            @SuppressWarnings("unchecked")
            ArgumentCaptor<UnaryOperator<Account>> transformCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

            transactionService.deleteTransaction(USER_ID, TRANSACTION_ID);

            verify(accountBalanceUpdateService).applyWithRetry(eq(USER_ID), eq(account), transformCaptor.capture());
            Account result = transformCaptor.getValue().apply(account);
            assertNotNull(result);
            assertEquals(0, new BigDecimal("990.00").compareTo(result.getCurrentBalance()));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if the transaction doesn't exist "
                + "(PF-818) -- this method's only orElseThrow guards the transaction lookup, not "
                + "an account lookup, unlike this ticket's original account-not-found framing")
        void shouldThrowOnTransactionNotFound() {
            when(transactionRepository.findById(TRANSACTION_ID, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> transactionService.deleteTransaction(USER_ID, TRANSACTION_ID));
            verify(accountBalanceUpdateService, never()).applyWithRetry(any(), any(), any());
        }
    }

    @Nested
    @DisplayName("Lookup Methods")
    class LookupTests {
        @Test
        @DisplayName("PF-856: should return the repository's actual content, not just confirm it "
                + "was called -- a mutant that discards the real result and returns empty anyway "
                + "was previously invisible to this test")
        void shouldGetCountByCategory() {
            CategoryTransactionsDto expected = new CategoryTransactionsDto(
                    CategoryDto.builder().id(5L).name(CATEGORY_NAME_GROCERIES).build(), 3);
            when(transactionRepository.getCountByCategory(USER_ID)).thenReturn(List.of(expected));

            List<CategoryTransactionsDto> result = transactionService.getCountByCategory(USER_ID);

            assertEquals(1, result.size());
            assertEquals(expected, result.get(0));
            verify(transactionRepository).getCountByCategory(USER_ID);
        }

        @Test
        @DisplayName("PF-856: should return the mapped DTO's real content, not just an empty list")
        void shouldGetCategoriesWithTransactions() {
            Category category = Category.builder().id(5L).userId(USER_ID).name(CATEGORY_NAME_GROCERIES).build();
            when(transactionRepository.getCategoriesWithTransactions(USER_ID)).thenReturn(List.of(category));

            List<CategoryDto> result = transactionService.getCategoriesWithTransactions(USER_ID);

            assertEquals(1, result.size());
            assertEquals(5L, result.get(0).id());
            assertEquals(CATEGORY_NAME_GROCERIES, result.get(0).name());
            verify(transactionRepository).getCategoriesWithTransactions(USER_ID);
        }

        @Test
        @DisplayName("PF-856: should return the mapped DTO's real content, not just an empty list")
        void shouldGetMerchantsWithTransactions() {
            Merchant merchant = Merchant.builder().id(7L).userId(USER_ID).name("Costco").build();
            when(transactionRepository.getMerchantsWithTransactions(USER_ID)).thenReturn(List.of(merchant));

            List<MerchantDto> result = transactionService.getMerchantsWithTransactions(USER_ID);

            assertEquals(1, result.size());
            assertEquals(7L, result.get(0).id());
            assertEquals("Costco", result.get(0).name());
            verify(transactionRepository).getMerchantsWithTransactions(USER_ID);
        }
    }
}

package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissPatternRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissedPatternDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.DismissedPatternRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.RecurringTransactionRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecurringTransactionService Unit Tests")
class RecurringTransactionServiceTest {

    @Mock private RecurringTransactionRepository recurringRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private UserRepository userRepository;
    @Mock private MerchantRepository merchantRepository;
    @Mock private RecurringSuggestionFinder suggestionFinder;
    @Mock private DismissedPatternRepository dismissedRepository;

    @InjectMocks private RecurringTransactionService recurringService;

    private static final Long USER_ID = 1L;
    private static final Long RECURRING_ID = 100L;

    @Nested
    @DisplayName("getRecurringTransactions")
    class GetRecurringTransactionsTests {
        @Test
        @DisplayName("should return mapped DTOs for active recurring transactions")
        void shouldReturnList() {
            RecurringTransaction rt = RecurringTransaction.builder()
                    .id(RECURRING_ID)
                    .userId(USER_ID)
                    .frequency("MONTHLY")
                    .active(true)
                    .build();
            when(recurringRepository.findAllByUserId(USER_ID)).thenReturn(List.of(rt));

            List<RecurringTransactionDto> result = recurringService.getRecurringTransactions(USER_ID);

            assertEquals(1, result.size());
            assertEquals(RECURRING_ID, result.get(0).id());
        }
    }

    @Nested
    @DisplayName("findSuggestions")
    class FindSuggestionsTests {
        @Test
        @DisplayName("should delegate to RecurringSuggestionFinder and return its result unchanged")
        void shouldDelegateToSuggestionFinder() {
            List<RecurringSuggestionDto> expected = List.of();
            when(suggestionFinder.findSuggestions(USER_ID)).thenReturn(expected);

            List<RecurringSuggestionDto> result = recurringService.findSuggestions(USER_ID);

            assertSame(expected, result);
            verify(suggestionFinder).findSuggestions(USER_ID);
        }
    }

    @Nested
    @DisplayName("createRecurringTransaction")
    class CreateRecurringTransactionTests {

        @Test
        @DisplayName("should create successfully when everything is valid")
        void shouldCreate() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
            when(accountRepository.findById(10L)).thenReturn(Optional.of(Account.builder().id(10L).userId(USER_ID).build()));
            when(merchantRepository.findByIdAndUserId(20L, USER_ID)).thenReturn(Optional.of(Merchant.builder().id(20L).build()));
            when(recurringRepository.insert(any(), eq(USER_ID))).thenReturn(1);

            RecurringTransactionCreateRequest request = RecurringTransactionCreateRequest.builder()
                    .userId(USER_ID).accountId(10L).merchantId(20L).build();

            int result = recurringService.createRecurringTransaction(USER_ID, request);

            assertEquals(1, result);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if user not found")
        void shouldThrowOnUserNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
            assertThrows(ResourceNotFoundException.class, () -> recurringService.createRecurringTransaction(USER_ID, null));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if account not found")
        void shouldThrowOnAccountNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().build()));
            when(accountRepository.findById(10L)).thenReturn(Optional.empty());
            RecurringTransactionCreateRequest request = RecurringTransactionCreateRequest.builder().accountId(10L).build();
            assertThrows(ResourceNotFoundException.class, () -> recurringService.createRecurringTransaction(USER_ID, request));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if account not owned by user")
        void shouldThrowOnAccountNotOwned() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().build()));
            when(accountRepository.findById(10L)).thenReturn(Optional.of(Account.builder().userId(999L).build()));
            RecurringTransactionCreateRequest request = RecurringTransactionCreateRequest.builder().accountId(10L).build();
            assertThrows(AccessDeniedException.class, () -> recurringService.createRecurringTransaction(USER_ID, request));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if merchant not found")
        void shouldThrowOnMerchantNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().build()));
            when(merchantRepository.findByIdAndUserId(20L, USER_ID)).thenReturn(Optional.empty());
            RecurringTransactionCreateRequest request = RecurringTransactionCreateRequest.builder().merchantId(20L).build();
            assertThrows(ResourceNotFoundException.class, () -> recurringService.createRecurringTransaction(USER_ID, request));
        }
    }

    @Nested
    @DisplayName("updateRecurringTransaction")
    class UpdateRecurringTransactionTests {

        @Test
        @DisplayName("should update successfully when ownership and account are valid")
        void shouldUpdate() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(USER_ID).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            when(accountRepository.findById(10L)).thenReturn(Optional.of(Account.builder().id(10L).userId(USER_ID).build()));
            when(merchantRepository.findByIdAndUserId(20L, USER_ID)).thenReturn(Optional.of(Merchant.builder().id(20L).build()));
            when(recurringRepository.update(any(), eq(USER_ID))).thenReturn(1);

            RecurringTransactionUpdateRequest request = RecurringTransactionUpdateRequest.builder()
                    .id(RECURRING_ID).accountId(10L).merchantId(20L).build();

            int result = recurringService.updateRecurringTransaction(USER_ID, request);

            assertEquals(1, result);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if recurring not found")
        void shouldThrowOnNotFound() {
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.empty());
            assertThrows(ResourceNotFoundException.class, () -> recurringService.updateRecurringTransaction(USER_ID, RecurringTransactionUpdateRequest.builder().id(RECURRING_ID).build()));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if not owned")
        void shouldThrowOnrtOwnership() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(999L).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            assertThrows(AccessDeniedException.class, () -> recurringService.updateRecurringTransaction(USER_ID, RecurringTransactionUpdateRequest.builder().id(RECURRING_ID).build()));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if account not found during update")
        void shouldThrowOnAccountNotFound() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(USER_ID).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            when(accountRepository.findById(10L)).thenReturn(Optional.empty());
            RecurringTransactionUpdateRequest request = RecurringTransactionUpdateRequest.builder().id(RECURRING_ID).accountId(10L).build();
            assertThrows(ResourceNotFoundException.class, () -> recurringService.updateRecurringTransaction(USER_ID, request));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if account not owned during update")
        void shouldThrowOnAccountNotOwned() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(USER_ID).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            when(accountRepository.findById(10L)).thenReturn(Optional.of(Account.builder().userId(999L).build()));
            RecurringTransactionUpdateRequest request = RecurringTransactionUpdateRequest.builder().id(RECURRING_ID).accountId(10L).build();
            assertThrows(AccessDeniedException.class, () -> recurringService.updateRecurringTransaction(USER_ID, request));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if merchant not found during update")
        void shouldThrowOnMerchantNotFound() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(USER_ID).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            when(merchantRepository.findByIdAndUserId(20L, USER_ID)).thenReturn(Optional.empty());
            RecurringTransactionUpdateRequest request = RecurringTransactionUpdateRequest.builder().id(RECURRING_ID).merchantId(20L).build();
            assertThrows(ResourceNotFoundException.class, () -> recurringService.updateRecurringTransaction(USER_ID, request));
        }
    }

    @Nested
    @DisplayName("deleteRecurringTransaction")
    class DeleteRecurringTransactionTests {

        @Test
        @DisplayName("should delete successfully if owned")
        void shouldDelete() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(USER_ID).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            when(recurringRepository.delete(RECURRING_ID, USER_ID)).thenReturn(1);

            int result = recurringService.deleteRecurringTransaction(USER_ID, RECURRING_ID);

            assertEquals(1, result);
        }

        @Test
        @DisplayName("should throw AccessDeniedException if not owned")
        void shouldThrowOnrtOwnership() {
            RecurringTransaction rt = RecurringTransaction.builder().id(RECURRING_ID).userId(999L).build();
            when(recurringRepository.findById(RECURRING_ID)).thenReturn(Optional.of(rt));
            assertThrows(AccessDeniedException.class, () -> recurringService.deleteRecurringTransaction(USER_ID, RECURRING_ID));
        }
    }

    @Nested
    @DisplayName("getRecurringTransactions projection")
    class ProjectionTests {

        private static final String MONTHLY = "MONTHLY";

        @Test
        @DisplayName("should return paused items with projection fields and leave the stored amount alone")
        void shouldReturnPausedWithProjection() {
            RecurringTransaction paused = RecurringTransaction.builder()
                    .id(RECURRING_ID).userId(USER_ID).frequency(MONTHLY).active(false)
                    .amount(new java.math.BigDecimal("10.00"))
                    .nextDate(java.time.LocalDate.now().plusDays(10))
                    .build();
            when(recurringRepository.findAllByUserId(USER_ID)).thenReturn(List.of(paused));
            when(recurringRepository.findRecentChargesByRecurringId(USER_ID)).thenReturn(java.util.Map.of(
                    RECURRING_ID, List.of(
                            new com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge(
                                    java.time.LocalDate.now().minusDays(5), new java.math.BigDecimal("12.00")),
                            new com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge(
                                    java.time.LocalDate.now().minusDays(35), new java.math.BigDecimal("12.00")))));

            List<RecurringTransactionDto> result = recurringService.getRecurringTransactions(USER_ID);

            assertEquals(1, result.size());
            assertFalse(result.get(0).active());
            assertEquals(0, new java.math.BigDecimal("10.00").compareTo(result.get(0).amount()));
            assertEquals(0, new java.math.BigDecimal("12.00").compareTo(result.get(0).lastChargeAmount()));
            assertEquals(java.time.LocalDate.now().minusDays(5).plusMonths(1), result.get(0).projectedNextDate());
            assertNotNull(result.get(0).priceChange());
        }

        @Test
        @DisplayName("should order items by their projected next date")
        void shouldOrderByProjectedNextDate() {
            java.time.LocalDate today = java.time.LocalDate.now();
            RecurringTransaction later = RecurringTransaction.builder().id(1L).userId(USER_ID).frequency(MONTHLY)
                    .amount(java.math.BigDecimal.TEN).nextDate(today.plusDays(20)).active(true).build();
            RecurringTransaction sooner = RecurringTransaction.builder().id(2L).userId(USER_ID).frequency(MONTHLY)
                    .amount(java.math.BigDecimal.TEN).nextDate(today.plusDays(2)).active(true).build();
            when(recurringRepository.findAllByUserId(USER_ID)).thenReturn(List.of(later, sooner));

            List<RecurringTransactionDto> result = recurringService.getRecurringTransactions(USER_ID);

            assertEquals(List.of(2L, 1L), result.stream().map(RecurringTransactionDto::id).toList());
        }
    }

    @Nested
    @DisplayName("dismissed patterns")
    class DismissedPatternTests {

        @Test
        @DisplayName("should fold the key before storing a dismissal")
        void shouldFoldKeyOnDismiss() {
            when(dismissedRepository.insert(USER_ID, "net flix", "Net  Flix")).thenReturn(5L);

            Long id = recurringService.dismissPattern(USER_ID, new DismissPatternRequest("  Net   FLIX ", "Net  Flix"));

            assertEquals(5L, id);
            verify(dismissedRepository).insert(USER_ID, "net flix", "Net  Flix");
        }

        @Test
        @DisplayName("should list the user's dismissals")
        void shouldListDismissals() {
            DismissedPatternDto dto = new DismissedPatternDto(5L, "net flix", "Net Flix", null);
            when(dismissedRepository.findByUserId(USER_ID)).thenReturn(List.of(dto));

            assertEquals(List.of(dto), recurringService.getDismissedPatterns(USER_ID));
        }

        @Test
        @DisplayName("should restore a dismissal the user owns")
        void shouldRestore() {
            when(dismissedRepository.deleteByIdAndUserId(5L, USER_ID)).thenReturn(1);

            recurringService.restoreDismissedPattern(USER_ID, 5L);

            verify(dismissedRepository).deleteByIdAndUserId(5L, USER_ID);
        }

        @Test
        @DisplayName("should throw not found when restoring someone else's dismissal")
        void shouldThrowWhenNotOwned() {
            when(dismissedRepository.deleteByIdAndUserId(5L, USER_ID)).thenReturn(0);

            assertThrows(ResourceNotFoundException.class, () -> recurringService.restoreDismissedPattern(USER_ID, 5L));
        }
    }
}

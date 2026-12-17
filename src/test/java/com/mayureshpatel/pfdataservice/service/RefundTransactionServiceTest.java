package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.categorization.TransactionCategorizer;
import com.mayureshpatel.pfdataservice.service.transfer.TransferMatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("TransactionService with refunds (PF-1041)")
class RefundTransactionServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long DERIVED_ID = 10L;
    private static final Long MANUAL_ID = 20L;
    private static final Long TX_ID = 100L;
    private static final String REFUND = "REFUND";
    private static final BigDecimal THIRTY = new BigDecimal("30.00");
    private static final BigDecimal MINUS_THIRTY = new BigDecimal("-30.00");

    private TransactionRepository transactionRepository;
    private TransactionService service;
    private Account derived;
    private Account manual;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        AccountRepository accountRepository = mock(AccountRepository.class);
        service = new TransactionService(transactionRepository, accountRepository, mock(CategoryRepository.class),
                mock(TransactionCategorizer.class), mock(CategoryRuleRepository.class), mock(TransferMatcher.class),
                mock(MerchantService.class), new AccountBalanceUpdateService(accountRepository));
        derived = Account.builder().id(DERIVED_ID).userId(USER_ID).currentBalance(BigDecimal.ZERO).version(1L)
                .balanceMode(BalanceMode.DERIVED).build();
        manual = Account.builder().id(MANUAL_ID).userId(USER_ID).currentBalance(BigDecimal.ZERO).version(1L)
                .balanceMode(BalanceMode.MANUAL).build();
        when(accountRepository.findById(DERIVED_ID)).thenReturn(Optional.of(derived));
        when(accountRepository.findById(MANUAL_ID)).thenReturn(Optional.of(manual));
        when(accountRepository.updateBalance(eq(USER_ID), anyLong(), any(BigDecimal.class), anyLong())).thenReturn(1);
        when(transactionRepository.insert(any(Transaction.class))).thenReturn(1);
        when(transactionRepository.update(eq(USER_ID), any(Transaction.class))).thenReturn(1);
    }

    private TransactionCreateRequest create(Long accountId, BigDecimal amount) {
        return TransactionCreateRequest.builder().accountId(accountId).amount(amount).type(REFUND)
                .description("Returned shoes").build();
    }

    private TransactionUpdateRequest update(Long accountId, BigDecimal amount) {
        return TransactionUpdateRequest.builder().id(TX_ID).accountId(accountId).amount(amount).type(REFUND)
                .description("Returned shoes").build();
    }

    private void givenExpenseOn(Account account) {
        Transaction existing = Transaction.builder().id(TX_ID).account(account).amount(THIRTY)
                .type(TransactionType.EXPENSE).build();
        when(transactionRepository.findById(TX_ID, USER_ID)).thenReturn(Optional.of(existing));
    }

    @Test
    @DisplayName("createTransaction rejects a refund on a hand-balance account")
    void create_shouldRejectRefundOnManualAccount() {
        TransactionCreateRequest request = create(MANUAL_ID, THIRTY);

        assertThrows(IllegalArgumentException.class, () -> service.createTransaction(USER_ID, request));

        verify(transactionRepository, never()).insert(any(Transaction.class));
    }

    @Test
    @DisplayName("updateTransaction rejects turning a row on a hand-balance account into a refund")
    void update_shouldRejectRefundOnManualAccount() {
        givenExpenseOn(manual);
        TransactionUpdateRequest request = update(MANUAL_ID, THIRTY);

        assertThrows(IllegalArgumentException.class, () -> service.updateTransaction(USER_ID, request));

        verify(transactionRepository, never()).update(eq(USER_ID), any(Transaction.class));
    }

    @Test
    @DisplayName("updateTransaction rejects moving a refund onto a hand-balance account")
    void update_shouldRejectMovingRefundToManualAccount() {
        givenExpenseOn(derived);
        TransactionUpdateRequest request = update(MANUAL_ID, THIRTY);

        assertThrows(IllegalArgumentException.class, () -> service.updateTransaction(USER_ID, request));

        verify(transactionRepository, never()).update(eq(USER_ID), any(Transaction.class));
    }

    @Test
    @DisplayName("createTransaction stores a refund sent with a negative amount as positive")
    void create_shouldStoreNegativeRefundAsPositive() {
        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);

        service.createTransaction(USER_ID, create(DERIVED_ID, MINUS_THIRTY));

        verify(transactionRepository).insert(saved.capture());
        assertEquals(0, THIRTY.compareTo(saved.getValue().getAmount()));
    }

    @Test
    @DisplayName("updateTransaction stores a refund sent with a negative amount as positive")
    void update_shouldStoreNegativeRefundAsPositive() {
        givenExpenseOn(derived);
        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);

        service.updateTransaction(USER_ID, update(DERIVED_ID, MINUS_THIRTY));

        verify(transactionRepository).update(eq(USER_ID), saved.capture());
        assertEquals(0, THIRTY.compareTo(saved.getValue().getAmount()));
    }
}

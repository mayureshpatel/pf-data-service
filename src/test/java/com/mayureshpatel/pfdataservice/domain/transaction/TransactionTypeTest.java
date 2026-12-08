package com.mayureshpatel.pfdataservice.domain.transaction;

import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("TransactionType net-change rules")
class TransactionTypeTest {
    private static final String FORTY = "40.00";

    @ParameterizedTest
    @EnumSource(value = TransactionType.class, names = {"CONTRIBUTION", "EMPLOYER_CONTRIBUTION", "EARNINGS"})
    @DisplayName("Transaction.getNetChange is +abs for contribution and earnings types")
    void transactionNetChange_shouldBePositiveAbs(TransactionType type) {
        Transaction negative = Transaction.builder().type(type).amount(new BigDecimal("-40.00")).build();
        Transaction positive = Transaction.builder().type(type).amount(new BigDecimal(FORTY)).build();

        assertEquals(new BigDecimal(FORTY), negative.getNetChange());
        assertEquals(new BigDecimal(FORTY), positive.getNetChange());
    }

    @ParameterizedTest
    @EnumSource(value = TransactionType.class, names = {"CONTRIBUTION", "EMPLOYER_CONTRIBUTION", "EARNINGS"})
    @DisplayName("TransactionCreateRequest.getNetChange is +abs for contribution and earnings types")
    void requestNetChange_shouldBePositiveAbs(TransactionType type) {
        TransactionCreateRequest request = TransactionCreateRequest.builder()
                .type(type.name()).amount(new BigDecimal("-40.00")).build();

        assertEquals(new BigDecimal(FORTY), request.getNetChange());
    }

    @Test
    @DisplayName("a refund is money in, but neither income nor expense (PF-1039)")
    void refund_shouldRaiseTheBalanceWithoutBeingIncomeOrExpense() {
        Transaction refund = Transaction.builder().type(TransactionType.REFUND).amount(new BigDecimal("-50.00")).build();
        TransactionCreateRequest request = TransactionCreateRequest.builder()
                .type("REFUND").amount(new BigDecimal("50.00")).build();

        assertEquals(new BigDecimal("50.00"), refund.getNetChange());
        assertEquals(new BigDecimal("50.00"), request.getNetChange());
        assertFalse(TransactionType.REFUND.isIncome());
        assertFalse(TransactionType.REFUND.isExpense());
    }
}

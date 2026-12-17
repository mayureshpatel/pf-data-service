package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;

import java.math.BigDecimal;

final class RefundRules {

    private RefundRules() {
    }

    static void requireDerivedAccount(Account account, TransactionType type) {
        if (type == TransactionType.REFUND && account.isManualBalance()) {
            throw new IllegalArgumentException(
                    "A refund can only be recorded on an account whose balance follows its transactions.");
        }
    }

    static BigDecimal storedAmount(TransactionType type, BigDecimal amount) {
        return type == TransactionType.REFUND && amount != null ? amount.abs() : amount;
    }
}

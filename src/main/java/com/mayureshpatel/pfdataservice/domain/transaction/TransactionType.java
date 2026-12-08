package com.mayureshpatel.pfdataservice.domain.transaction;

public enum TransactionType {
    INCOME,
    EXPENSE,
    TRANSFER,
    TRANSFER_IN,
    TRANSFER_OUT,
    ADJUSTMENT,
    CONTRIBUTION,
    EMPLOYER_CONTRIBUTION,
    EARNINGS,
    REFUND;

    public boolean isExpense() {
        return this == EXPENSE || this == TRANSFER_OUT;
    }

    public boolean isTransfer() {
        return this == TRANSFER;
    }

    public boolean isIncome() {
        return this == INCOME || this == TRANSFER_IN;
    }

    public boolean marksAsTransferIn() {
        return this == INCOME || this == REFUND;
    }

    public boolean isAdjustment() {
        return this == ADJUSTMENT;
    }

    public static boolean isContributionOrEarnings(TransactionType type) {
        return type == CONTRIBUTION || type == EMPLOYER_CONTRIBUTION || type == EARNINGS;
    }
}

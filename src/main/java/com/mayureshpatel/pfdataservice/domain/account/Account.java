package com.mayureshpatel.pfdataservice.domain.account;

import java.time.LocalDate;
import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.currency.Currency;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.math.BigDecimal;

@Getter
@Builder(toBuilder = true)
@ToString
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Account {

    @EqualsAndHashCode.Include
    private final Long id;
    private final Long userId;
    private final String name;
    private final AccountType type;
    @Builder.Default
    private final BigDecimal currentBalance = BigDecimal.ZERO;
    @ToString.Exclude
    private final Currency currency;
    private final Long version;
    private final String bankCode;
    private final LocalDate openedOn;
    @Builder.Default
    private final BalanceMode balanceMode = BalanceMode.DERIVED;
    private final BigDecimal moneyIn;
    private final BigDecimal latestRecordedBalance;
    @Builder.Default
    private final long transactionCount = 0L;
    @ToString.Exclude
    private final TableAudit audit;

    public boolean isManualBalance() {
        return balanceMode == BalanceMode.MANUAL;
    }

    public Account applyTransaction(Transaction transaction) {
        if (isManualBalance()) {
            return this;
        }
        BigDecimal balance = this.currentBalance != null ? this.currentBalance : BigDecimal.ZERO;
        return this.toBuilder()
                .currentBalance(balance.add(transaction.getNetChange()))
                .build();
    }

    public Account applyTransaction(TransactionCreateRequest transaction) {
        if (isManualBalance()) {
            return this;
        }
        BigDecimal balance = this.currentBalance != null ? this.currentBalance : BigDecimal.ZERO;
        return this.toBuilder()
                .currentBalance(balance.add(transaction.getNetChange()))
                .build();
    }

    public Account undoTransaction(Transaction transaction) {
        if (isManualBalance()) {
            return this;
        }
        BigDecimal balance = this.currentBalance != null ? this.currentBalance : BigDecimal.ZERO;
        return this.toBuilder()
                .currentBalance(balance.subtract(transaction.getNetChange()))
                .build();
    }

    public Account undoTransaction(TransactionCreateRequest transaction) {
        if (isManualBalance()) {
            return this;
        }
        BigDecimal balance = this.currentBalance != null ? this.currentBalance : BigDecimal.ZERO;
        return this.toBuilder()
                .currentBalance(balance.subtract(transaction.getNetChange()))
                .build();
    }
}

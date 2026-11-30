package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class NetWorthBooks {

    private static final Set<String> LIQUID_TYPES = Set.of("CHECKING", "SAVINGS", "CASH");

    private final Map<Long, Map<YearMonth, BigDecimal>> flows;
    private final LocalDate today;

    NetWorthBooks(Map<Long, Map<YearMonth, BigDecimal>> flows, LocalDate today) {
        this.flows = flows;
        this.today = today;
    }

    record Position(BigDecimal assets, BigDecimal debts, BigDecimal liquid) {

        BigDecimal netWorth() {
            return assets.subtract(debts);
        }
    }

    BigDecimal balance(Account account, LocalDate monthEnd) {
        if (!NetWorthBalances.existedAsOf(account.getAudit() == null ? null : account.getAudit().getCreatedAt(), monthEnd)) {
            return null;
        }
        return rawBalance(account, monthEnd);
    }

    BigDecimal rawBalance(Account account, LocalDate monthEnd) {
        return NetWorthBalances.balanceAt(account.getCurrentBalance(), flows.getOrDefault(account.getId(), Map.of()), monthEnd, today);
    }

    Position position(List<Account> accounts, LocalDate monthEnd) {
        BigDecimal assets = BigDecimal.ZERO;
        BigDecimal owed = BigDecimal.ZERO;
        BigDecimal liquid = BigDecimal.ZERO;
        for (Account account : accounts) {
            BigDecimal balance = balance(account, monthEnd);
            if (balance == null) {
                continue;
            }
            if (account.getType().isAsset()) {
                assets = assets.add(balance);
            } else {
                owed = owed.add(balance.abs());
            }
            if (LIQUID_TYPES.contains(account.getType().getCode())) {
                liquid = liquid.add(balance);
            }
        }
        return new Position(assets, owed, liquid);
    }

    BigDecimal sum(List<Account> accounts, LocalDate monthEnd) {
        BigDecimal total = BigDecimal.ZERO;
        for (Account account : accounts) {
            BigDecimal balance = balance(account, monthEnd);
            total = balance == null ? total : total.add(display(account, balance));
        }
        return total;
    }

    BigDecimal sumOrNull(List<Account> accounts, LocalDate monthEnd) {
        boolean anyExisted = accounts.stream().anyMatch(a -> balance(a, monthEnd) != null);
        return anyExisted ? sum(accounts, monthEnd) : null;
    }

    private static BigDecimal display(Account account, BigDecimal balance) {
        return account.getType().isAsset() ? balance : balance.abs().negate();
    }
}

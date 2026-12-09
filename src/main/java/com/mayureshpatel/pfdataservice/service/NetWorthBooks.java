package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import java.util.NavigableMap;
import java.util.Collections;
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
    private final Map<Long, LocalDate> firstTransactions;
    private final Map<Long, NavigableMap<LocalDate, BigDecimal>> recordedBalances;
    private final LocalDate today;

    NetWorthBooks(Map<Long, Map<YearMonth, BigDecimal>> flows, Map<Long, LocalDate> firstTransactions,
                  Map<Long, NavigableMap<LocalDate, BigDecimal>> recordedBalances, LocalDate today) {
        this.flows = flows;
        this.firstTransactions = firstTransactions;
        this.recordedBalances = recordedBalances;
        this.today = today;
    }

    record Position(BigDecimal assets, BigDecimal debts, BigDecimal liquid) {

        BigDecimal netWorth() {
            return assets.subtract(debts);
        }
    }

    BigDecimal balance(Account account, LocalDate monthEnd) {
        boolean counted = isRecordedByHand(account, monthEnd)
                ? recorded(account).floorKey(monthEnd) != null
                : NetWorthBalances.existedAsOf(startOf(account), monthEnd);
        return counted ? rawBalance(account, monthEnd) : null;
    }

    BigDecimal rawBalance(Account account, LocalDate monthEnd) {
        if (!isRecordedByHand(account, monthEnd)) {
            return NetWorthBalances.balanceAt(account.getCurrentBalance(), flows.getOrDefault(account.getId(), Map.of()), monthEnd, today);
        }
        NavigableMap<LocalDate, BigDecimal> history = recorded(account);
        Map.Entry<LocalDate, BigDecimal> entry = history.floorEntry(monthEnd);
        if (entry == null) {
            entry = history.firstEntry();
        }
        return entry == null ? account.getCurrentBalance() : signedLikeCurrent(account, entry.getValue());
    }

    private static BigDecimal signedLikeCurrent(Account account, BigDecimal recorded) {
        if (account.getType().isAsset()) {
            return recorded;
        }
        return account.getCurrentBalance().signum() < 0 ? recorded.abs().negate() : recorded.abs();
    }

    private boolean isRecordedByHand(Account account, LocalDate monthEnd) {
        return account.isManualBalance() && monthEnd.isBefore(today);
    }

    private NavigableMap<LocalDate, BigDecimal> recorded(Account account) {
        return recordedBalances.getOrDefault(account.getId(), Collections.emptyNavigableMap());
    }

    private LocalDate startOf(Account account) {
        LocalDate opened = account.getOpenedOn();
        LocalDate first = firstTransactions.get(account.getId());
        if (opened != null && (first == null || opened.isBefore(first))) {
            return opened;
        }
        if (first != null) {
            return first;
        }
        TableAudit audit = account.getAudit();
        return audit == null || audit.getCreatedAt() == null ? null : audit.getCreatedAt().toLocalDate();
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

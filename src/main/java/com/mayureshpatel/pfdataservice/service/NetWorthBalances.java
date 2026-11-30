package com.mayureshpatel.pfdataservice.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class NetWorthBalances {

    private NetWorthBalances() {
    }

    public static List<LocalDate> monthEnds(LocalDate startDate, LocalDate endDate) {
        List<LocalDate> ends = new ArrayList<>();
        YearMonth month = YearMonth.from(startDate);
        YearMonth last = YearMonth.from(endDate);
        while (!month.isAfter(last)) {
            ends.add(month.atEndOfMonth());
            month = month.plusMonths(1);
        }
        return ends;
    }

    public static BigDecimal balanceAt(BigDecimal currentBalance, Map<YearMonth, BigDecimal> netFlowByMonth,
                                       LocalDate monthEnd, LocalDate today) {
        if (!monthEnd.isBefore(today)) {
            return currentBalance;
        }
        YearMonth month = YearMonth.from(monthEnd);
        BigDecimal later = BigDecimal.ZERO;
        for (Map.Entry<YearMonth, BigDecimal> flow : netFlowByMonth.entrySet()) {
            if (flow.getKey().isAfter(month)) {
                later = later.add(flow.getValue());
            }
        }
        return currentBalance.subtract(later);
    }

    public static boolean existedAsOf(OffsetDateTime createdAt, LocalDate date) {
        return createdAt == null || !createdAt.toLocalDate().isAfter(date);
    }
}

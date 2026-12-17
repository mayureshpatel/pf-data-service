package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreMeasure;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreSide;
import com.mayureshpatel.pfdataservice.repository.transaction.ExploreRepository.ExploreRowData;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class ExploreMeasures {

    private static final int RATE_SCALE = 4;
    private static final int AVERAGE_SCALE = 2;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public static BigDecimal value(ExploreMeasure measure, ExploreSide side, ExploreRowData data) {
        return switch (measure) {
            case SPENDING -> data.expense();
            case INCOME -> data.income();
            case NET -> data.income().subtract(data.expense());
            case SAVINGS_RATE -> savingsRate(data);
            case COUNT -> BigDecimal.valueOf(sideCount(side, data));
            case AVERAGE -> average(side, data);
        };
    }

    public static boolean hasActivity(ExploreMeasure measure, ExploreSide side, ExploreRowData data) {
        return count(measure, side, data) > 0;
    }

    public static long count(ExploreMeasure measure, ExploreSide side, ExploreRowData data) {
        return switch (measure) {
            case SPENDING -> data.expenseCount() + data.refundCount();
            case INCOME -> data.incomeCount();
            case NET, SAVINGS_RATE -> data.incomeCount() + data.expenseCount() + data.refundCount();
            case COUNT -> sideCount(side, data);
            case AVERAGE -> purchaseCount(side, data);
        };
    }

    public static ExploreRowData sum(List<ExploreRowData> rows) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        long incomeCount = 0;
        long expenseCount = 0;
        BigDecimal refunded = BigDecimal.ZERO;
        long refundCount = 0;
        for (ExploreRowData row : rows) {
            income = income.add(row.income());
            expense = expense.add(row.expense());
            incomeCount += row.incomeCount();
            expenseCount += row.expenseCount();
            refunded = refunded.add(row.refunded());
            refundCount += row.refundCount();
        }
        return new ExploreRowData(null, "Total", income, expense, incomeCount, expenseCount, refunded, refundCount);
    }

    public static BigDecimal refunded(ExploreMeasure measure, ExploreRowData data) {
        return measure == ExploreMeasure.SPENDING ? data.refunded() : BigDecimal.ZERO;
    }

    public static long refundCount(ExploreMeasure measure, ExploreRowData data) {
        return measure == ExploreMeasure.SPENDING ? data.refundCount() : 0;
    }

    private static long sideCount(ExploreSide side, ExploreRowData data) {
        return side == ExploreSide.INCOME ? data.incomeCount() : data.expenseCount() + data.refundCount();
    }

    private static BigDecimal savingsRate(ExploreRowData data) {
        if (data.income().signum() == 0) {
            return null;
        }
        return data.income().subtract(data.expense())
                .divide(data.income(), RATE_SCALE, RoundingMode.HALF_UP)
                .multiply(HUNDRED);
    }

    private static long purchaseCount(ExploreSide side, ExploreRowData data) {
        return side == ExploreSide.INCOME ? data.incomeCount() : data.expenseCount();
    }

    private static BigDecimal average(ExploreSide side, ExploreRowData data) {
        long count = purchaseCount(side, data);
        if (count == 0) {
            return null;
        }
        BigDecimal total = side == ExploreSide.INCOME ? data.income() : data.expense().add(data.refunded());
        return total.divide(BigDecimal.valueOf(count), AVERAGE_SCALE, RoundingMode.HALF_UP);
    }
}

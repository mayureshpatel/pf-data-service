package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.dashboard.*;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantBreakdownDto;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private static final ZoneId UTC_ZONE = java.time.ZoneOffset.UTC;

    private final TransactionReportRepository transactionReportRepository;
    private final MerchantRepository merchantRepository;
    private final TransactionService transactionService;

    public DashboardData getDashboardData(Long userId, int month, int year) {
        OffsetDateTime startOfMonth = ZonedDateTime.of(year, month, 1, 0, 0, 0, 0, UTC_ZONE).toOffsetDateTime();
        OffsetDateTime endOfMonth = endOfMonth(startOfMonth);

        BigDecimal totalIncome = transactionReportRepository.getSumByDateRange(userId, startOfMonth, endOfMonth, TransactionType.INCOME);
        BigDecimal totalExpenses = transactionReportRepository.getSumByDateRange(userId, startOfMonth, endOfMonth, TransactionType.EXPENSE);

        List<CategoryBreakdownDto> breakdown = transactionReportRepository.findCategoryTotals(userId, startOfMonth, endOfMonth);

        return DashboardData.builder()
                .totalIncome(totalIncome)
                .totalExpense(totalExpenses)
                .netSavings(totalIncome.subtract(totalExpenses))
                .categoryBreakdown(breakdown)
                .build();
    }

    public List<CategoryBreakdownDto> getCategoryBreakdown(Long userId, int month, int year) {
        OffsetDateTime startDate = ZonedDateTime.of(year, month, 1, 0, 0, 0, 0, UTC_ZONE).toOffsetDateTime();
        OffsetDateTime endDate = endOfMonth(startDate);

        return getCategoryBreakdown(userId, startDate, endDate);
    }

    public List<CategoryBreakdownDto> getCategoryBreakdown(Long userId, OffsetDateTime startDate, OffsetDateTime endDate) {
        return transactionReportRepository.findCategoryTotals(userId, startDate, endDate);
    }

    public List<MerchantBreakdownDto> getMerchantBreakdown(Long userId, int month, int year) {
        OffsetDateTime startDate = ZonedDateTime.of(year, month, 1, 0, 0, 0, 0, UTC_ZONE).toOffsetDateTime();
        OffsetDateTime endDate = endOfMonth(startDate);

        return getMerchantBreakdown(userId, startDate, endDate);
    }

    public List<MerchantBreakdownDto> getMerchantBreakdown(Long userId, OffsetDateTime startDate, OffsetDateTime endDate) {
        return this.merchantRepository.findMerchantTotals(userId, startDate, endDate);
    }

    public DashboardPulseDto getPulse(Long userId, int month, int year) {
        OffsetDateTime startCurrent = ZonedDateTime.of(year, month, 1, 0, 0, 0, 0, UTC_ZONE).toOffsetDateTime();
        OffsetDateTime endCurrent = endOfMonth(startCurrent);

        OffsetDateTime startPrevious = startCurrent.minusMonths(1);
        OffsetDateTime endPrevious = endOfMonth(startPrevious);

        return calculatePulse(userId, startCurrent, endCurrent, startPrevious, endPrevious);
    }

    public DashboardPulseDto getPulse(Long userId, OffsetDateTime startDate, OffsetDateTime endDate) {
        if (isYearToDateOrFullYear(startDate, endDate)) {
            OffsetDateTime startPrevious = startDate.minusYears(1);
            OffsetDateTime endPrevious = endOfDay(endDate.truncatedTo(ChronoUnit.DAYS).minusYears(1));
            return calculatePulse(userId, startDate, endDate, startPrevious, endPrevious);
        }

        if (startsMonthAndStaysInIt(startDate, endDate)) {
            OffsetDateTime startPrevious = startDate.minusMonths(1);
            int lastDayPrevious = startPrevious.toLocalDate().lengthOfMonth();
            boolean wholeMonth = endDate.getDayOfMonth() == endDate.toLocalDate().lengthOfMonth();
            int endDay = wholeMonth ? lastDayPrevious : Math.min(endDate.getDayOfMonth(), lastDayPrevious);
            OffsetDateTime endPrevious = endOfDay(startPrevious
                    .truncatedTo(ChronoUnit.DAYS)
                    .withDayOfMonth(endDay));
            return calculatePulse(userId, startDate, endDate, startPrevious, endPrevious);
        }

        long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        OffsetDateTime startPrevious = startDate.minusDays(days);
        OffsetDateTime endPrevious = endOfDay(startDate.minusDays(1));

        return calculatePulse(userId, startDate, endDate, startPrevious, endPrevious);
    }

    private boolean startsMonthAndStaysInIt(OffsetDateTime startDate, OffsetDateTime endDate) {
        return startDate.getDayOfMonth() == 1
                && endDate.isAfter(startDate)
                && endDate.getYear() == startDate.getYear()
                && endDate.getMonth() == startDate.getMonth();
    }

    private boolean isYearToDateOrFullYear(OffsetDateTime startDate, OffsetDateTime endDate) {
        boolean startsJanuaryFirst = startDate.getMonthValue() == 1 && startDate.getDayOfMonth() == 1;
        boolean sameYear = endDate.getYear() == startDate.getYear();
        boolean wholeJanuary = endDate.getMonthValue() == 1 && endDate.getDayOfMonth() == 31;
        return startsJanuaryFirst && sameYear && !wholeJanuary;
    }

    private DashboardPulseDto calculatePulse(
            Long userId,
            OffsetDateTime startCurrent, OffsetDateTime endCurrent,
            OffsetDateTime startPrevious, OffsetDateTime endPrevious) {

        BigDecimal currentIncome = getSum(userId, startCurrent, endCurrent, TransactionType.INCOME);
        BigDecimal previousIncome = getSum(userId, startPrevious, endPrevious, TransactionType.INCOME);

        BigDecimal currentExpense = getSum(userId, startCurrent, endCurrent, TransactionType.EXPENSE);
        BigDecimal previousExpense = getSum(userId, startPrevious, endPrevious, TransactionType.EXPENSE);

        return new DashboardPulseDto(
                currentIncome,
                previousIncome,
                currentExpense,
                previousExpense,
                calculateSavingsRate(currentIncome, currentExpense),
                calculateSavingsRate(previousIncome, previousExpense)
        );
    }

    public List<CashFlowTrendDto> getCashFlowTrend(Long userId) {
        LocalDate startDate = LocalDate.now().minusMonths(11).withDayOfMonth(1);
        List<Object[]> results = transactionReportRepository.findMonthlySums(userId, startDate);

        Map<String, CashFlowTrendDto> trendMap = results.stream().collect(Collectors.toMap(
                row -> ((Number) row[0]).intValue() + "-" + ((Number) row[1]).intValue(),
                row -> new CashFlowTrendDto(
                        ((Number) row[1]).intValue(),
                        ((Number) row[0]).intValue(),
                        TransactionType.INCOME.name().equals(row[2]) ? (BigDecimal) row[3] : BigDecimal.ZERO,
                        TransactionType.EXPENSE.name().equals(row[2]) ? (BigDecimal) row[3] : BigDecimal.ZERO
                ),
                (d1, d2) -> new CashFlowTrendDto(
                        d1.month(),
                        d1.year(),
                        d1.income().add(d2.income()),
                        d1.expense().add(d2.expense())
                )
        ));

        List<CashFlowTrendDto> trendList = new ArrayList<>();
        LocalDate iterator = startDate;
        LocalDate now = LocalDate.now();

        while (!iterator.isAfter(now)) {
            String key = iterator.getYear() + "-" + iterator.getMonthValue();
            trendList.add(trendMap.getOrDefault(key, new CashFlowTrendDto(
                    iterator.getMonthValue(),
                    iterator.getYear(),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO
            )));
            iterator = iterator.plusMonths(1);
        }

        return trendList;
    }

    public YtdSummaryDto getYtdSummary(Long userId, int year) {
        LocalDate today = LocalDate.now();
        int currentYear = today.getYear();

        if (year > currentYear) {
            return new YtdSummaryDto(year, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        OffsetDateTime startYtd = ZonedDateTime.of(year, 1, 1, 0, 0, 0, 0, UTC_ZONE).toOffsetDateTime();
        OffsetDateTime endYtd = (year == currentYear)
                ? ZonedDateTime.of(today.getYear(), today.getMonthValue(), today.getDayOfMonth(), 23, 59, 59, 0, UTC_ZONE).toOffsetDateTime()
                : ZonedDateTime.of(year, 12, 31, 23, 59, 59, 999999000, UTC_ZONE).toOffsetDateTime();

        BigDecimal income = getSum(userId, startYtd, endYtd, TransactionType.INCOME);
        BigDecimal expense = getSum(userId, startYtd, endYtd, TransactionType.EXPENSE);
        BigDecimal netSavings = income.subtract(expense);
        BigDecimal savingsRate = calculateSavingsRate(income, expense);

        return new YtdSummaryDto(year, income, expense, netSavings, savingsRate);
    }

    public List<ActionItemDto> getActionItems(Long userId) {
        List<ActionItemDto> actions = new ArrayList<>();

        int transferCount = transactionService.findPotentialTransfers(userId).size();
        if (transferCount > 0) {
            actions.add(new ActionItemDto(
                    ActionItemDto.ActionType.TRANSFER_REVIEW,
                    transferCount,
                    transferCount + " potential transfers found",
                    "/transactions?action=review-transfers"
            ));
        }

        BigDecimal uncategorizedSum = transactionReportRepository.getUncategorizedExpenseTotals(userId);
        if (uncategorizedSum != null && uncategorizedSum.compareTo(BigDecimal.ZERO) > 0) {
            long uncategorizedCount = transactionReportRepository.getUncategorizedExpenseCount(userId);
            actions.add(new ActionItemDto(
                    ActionItemDto.ActionType.UNCATEGORIZED,
                    uncategorizedCount,
                    "Uncategorized expenses found",
                    "/transactions?categoryName=null"
            ));
        }

        return actions;
    }

    private OffsetDateTime endOfMonth(OffsetDateTime startOfMonth) {
        return startOfMonth.plusMonths(1).minusSeconds(1);
    }

    private OffsetDateTime endOfDay(OffsetDateTime startOfDay) {
        return startOfDay.plusDays(1).minusSeconds(1);
    }

    private BigDecimal getSum(Long userId, OffsetDateTime start, OffsetDateTime end, TransactionType type) {
        BigDecimal sum = transactionReportRepository.getSumByDateRange(userId, start, end, type);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    private BigDecimal calculateSavingsRate(BigDecimal income, BigDecimal expense) {
        if (income.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }

        return income.subtract(expense)
                .divide(income, 4, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"));
    }
}

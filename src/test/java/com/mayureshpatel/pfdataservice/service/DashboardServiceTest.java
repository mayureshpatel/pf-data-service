package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.dto.dashboard.*;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransferSuggestionDto;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionReportRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DashboardService Unit Tests")
class DashboardServiceTest {

    @Mock private TransactionReportRepository transactionReportRepository;
    @Mock private MerchantRepository merchantRepository;
    @Mock private TransactionService transactionService;

    @InjectMocks private DashboardService dashboardService;

    private static final Long USER_ID = 1L;
    private static final String AMOUNT = "100.00";

    @Nested
    @DisplayName("getDashboardData")
    class GetDashboardDataTests {
        @Test
        @DisplayName("should aggregate income, expense and category breakdown")
        void shouldReturnDashboardData() {
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.INCOME))).thenReturn(new BigDecimal("5000.00"));
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.EXPENSE))).thenReturn(new BigDecimal("3000.00"));
            
            CategoryDto catDto = CategoryDto.builder().name("Food").build();
            when(transactionReportRepository.findCategoryTotals(eq(USER_ID), any(), any()))
                    .thenReturn(List.of(new CategoryBreakdownDto(catDto, new BigDecimal("500.00"))));

            DashboardData result = dashboardService.getDashboardData(USER_ID, 3, 2026);

            assertEquals(new BigDecimal("5000.00"), result.totalIncome());
            assertEquals(new BigDecimal("3000.00"), result.totalExpense());
            assertEquals(new BigDecimal("2000.00"), result.netSavings());
            assertEquals(1, result.categoryBreakdown().size());
        }

        @Test
        @DisplayName("should query through the end of the month's last day, not midnight (PF-196)")
        void shouldQueryThroughEndOfMonth() {
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), any())).thenReturn(BigDecimal.ZERO);
            when(transactionReportRepository.findCategoryTotals(eq(USER_ID), any(), any())).thenReturn(List.of());
            OffsetDateTime expectedEnd = OffsetDateTime.of(2026, 3, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getDashboardData(USER_ID, 3, 2026);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), any(), eq(expectedEnd), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), any(), eq(expectedEnd), eq(TransactionType.EXPENSE));
            verify(transactionReportRepository).findCategoryTotals(eq(USER_ID), any(), eq(expectedEnd));
        }
    }

    @Nested
    @DisplayName("getCategoryBreakdown")
    class GetCategoryBreakdownTests {
        @Test
        @DisplayName("should return breakdown from repository")
        void shouldReturnBreakdown() {
            when(transactionReportRepository.findCategoryTotals(eq(USER_ID), any(), any())).thenReturn(List.of());

            List<CategoryBreakdownDto> result = dashboardService.getCategoryBreakdown(USER_ID, 3, 2026);

            assertNotNull(result);
            verify(transactionReportRepository).findCategoryTotals(eq(USER_ID), any(), any());
        }

        @Test
        @DisplayName("should query through the end of the month's last day, not midnight (PF-196)")
        void shouldQueryThroughEndOfMonth() {
            when(transactionReportRepository.findCategoryTotals(eq(USER_ID), any(), any())).thenReturn(List.of());
            OffsetDateTime expectedEnd = OffsetDateTime.of(2026, 3, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getCategoryBreakdown(USER_ID, 3, 2026);

            verify(transactionReportRepository).findCategoryTotals(eq(USER_ID), any(), eq(expectedEnd));
        }
    }

    @Nested
    @DisplayName("getMerchantBreakdown")
    class GetMerchantBreakdownTests {
        @Test
        @DisplayName("should return merchant totals from repository")
        void shouldReturnMerchantTotals() {
            when(merchantRepository.findMerchantTotals(eq(USER_ID), any(), any())).thenReturn(List.of());

            List<MerchantBreakdownDto> result = dashboardService.getMerchantBreakdown(USER_ID, 3, 2026);

            assertNotNull(result);
            verify(merchantRepository).findMerchantTotals(eq(USER_ID), any(), any());
        }

        @Test
        @DisplayName("should query through the end of the month's last day, not midnight (PF-196)")
        void shouldQueryThroughEndOfMonth() {
            when(merchantRepository.findMerchantTotals(eq(USER_ID), any(), any())).thenReturn(List.of());
            OffsetDateTime expectedEnd = OffsetDateTime.of(2026, 3, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getMerchantBreakdown(USER_ID, 3, 2026);

            verify(merchantRepository).findMerchantTotals(eq(USER_ID), any(), eq(expectedEnd));
        }
    }

    @Nested
    @DisplayName("getPulse")
    class GetPulseTests {
        @Test
        @DisplayName("should calculate savings rate and handle zero income")
        void shouldCalculatePulse() {
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.INCOME))).thenReturn(new BigDecimal("1000.00"), new BigDecimal("0.00"));
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.EXPENSE))).thenReturn(new BigDecimal("500.00"), new BigDecimal("200.00"));

            DashboardPulseDto result = dashboardService.getPulse(USER_ID, 3, 2026);

            assertEquals(0, new BigDecimal("50.0000").compareTo(result.currentSavingsRate()));
            assertEquals(BigDecimal.ZERO, result.previousSavingsRate());
        }

        @Test
        @DisplayName("should calculate pulse for arbitrary date range")
        void shouldCalculatePulseForRange() {
            when(transactionReportRepository.getSumByDateRange(anyLong(), any(), any(), any())).thenReturn(BigDecimal.TEN);

            DashboardPulseDto result = dashboardService.getPulse(USER_ID, OffsetDateTime.now().minusDays(10), OffsetDateTime.now());

            assertNotNull(result);
            verify(transactionReportRepository, times(4)).getSumByDateRange(anyLong(), any(), any(), any());
        }

        @Test
        @DisplayName("should compute the previous period as exactly the prior calendar month, with no overlap (PF-195)")
        void shouldComputePreviousPeriodWithNoOverlap() {
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 2, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 2, 28, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, 3, 2026);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compute the previous period correctly across a year boundary (PF-195)")
        void shouldComputePreviousPeriodAcrossYearBoundary() {
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2025, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2025, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, 1, 2026);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compute a non-overlapping, same-length previous period for a mid-month explicit range (PF-195)")
        void shouldComputePreviousPeriodWithNoOverlapForExplicitRange() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 3, 11, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 4, 10, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 2, 8, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 3, 10, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compare a whole month against the prior calendar month, not a sliding window (PF-953)")
        void shouldCompareWholeMonthAgainstPriorCalendarMonth() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 10, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 10, 31, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 9, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 9, 30, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compare a 30-day month against the whole of a 31-day prior month (PF-953)")
        void shouldCompareShortMonthAgainstWholeLongerPriorMonth() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 9, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 9, 30, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 8, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 8, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compare month to date against the same days of the prior calendar month (PF-953)")
        void shouldCompareMonthToDateAgainstSameDaysOfPriorMonth() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 11, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 11, 18, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 10, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 10, 18, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should clamp a month-to-date end day to the length of a shorter prior month (PF-953)")
        void shouldClampMonthToDateToShorterPriorMonth() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 3, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 3, 31, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 2, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 2, 28, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compare a whole January against the prior December (PF-953)")
        void shouldCompareWholeJanuaryAgainstPriorDecember() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 1, 31, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2025, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2025, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compare a year-to-date range against the same dates the prior year")
        void shouldCompareYearToDateAgainstSameDatesPriorYear() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 11, 12, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2025, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2025, 11, 12, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should compare a full calendar year against the whole prior year")
        void shouldCompareFullYearAgainstWholePriorYear() {
            OffsetDateTime startDate = OffsetDateTime.of(2025, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2025, 12, 31, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2024, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2024, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should clamp Feb 29 to Feb 28 when the prior year is not a leap year")
        void shouldClampLeapDayWhenPriorYearIsNotLeap() {
            OffsetDateTime startDate = OffsetDateTime.of(2028, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2028, 2, 29, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2027, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2027, 2, 28, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should keep the same-length rule for a range that does not start on the 1st")
        void shouldKeepSameLengthRuleForNonJanuaryRange() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 10, 5, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 10, 17, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2026, 9, 22, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2026, 10, 4, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should keep the same-length rule for whole January, which already lands on December")
        void shouldKeepSameLengthRuleForWholeJanuary() {
            OffsetDateTime startDate = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime endDate = OffsetDateTime.of(2026, 1, 31, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedStartPrevious = OffsetDateTime.of(2025, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
            OffsetDateTime expectedEndPrevious = OffsetDateTime.of(2025, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, startDate, endDate);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), eq(expectedStartPrevious), eq(expectedEndPrevious), eq(TransactionType.EXPENSE));
        }

        @Test
        @DisplayName("should query the current period through the end of the month's last day, not midnight (PF-196)")
        void shouldQueryCurrentPeriodThroughEndOfMonth() {
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), any())).thenReturn(BigDecimal.ZERO);
            OffsetDateTime expectedEndCurrent = OffsetDateTime.of(2026, 3, 31, 23, 59, 59, 0, ZoneOffset.UTC);

            dashboardService.getPulse(USER_ID, 3, 2026);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), any(), eq(expectedEndCurrent), eq(TransactionType.INCOME));
            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), any(), eq(expectedEndCurrent), eq(TransactionType.EXPENSE));
        }
    }

    @Nested
    @DisplayName("getCashFlowTrend")
    class GetCashFlowTrendTests {
        @Test
        @DisplayName("should fill missing months with zero values")
        void shouldReturnContinuousTrend() {
            Object[] row = new Object[]{2026, 3, "INCOME", new BigDecimal(AMOUNT)};
            when(transactionReportRepository.findMonthlySums(eq(USER_ID), any())).thenReturn(List.<Object[]>of(row));

            List<CashFlowTrendDto> result = dashboardService.getCashFlowTrend(USER_ID);

            assertEquals(12, result.size());
            CashFlowTrendDto march = result.stream().filter(t -> t.month() == 3 && t.year() == 2026).findFirst().orElseThrow();
            assertEquals(new BigDecimal(AMOUNT), march.income());
            assertEquals(BigDecimal.ZERO, march.expense());
        }

        @Test
        @DisplayName("should sum multiple rows for same month (Income and Expense)")
        void shouldSumMonthlyTypes() {
            Object[] row1 = new Object[]{2026, 3, "INCOME", new BigDecimal(AMOUNT)};
            Object[] row2 = new Object[]{2026, 3, "EXPENSE", new BigDecimal("50.00")};
            when(transactionReportRepository.findMonthlySums(eq(USER_ID), any())).thenReturn(List.<Object[]>of(row1, row2));

            List<CashFlowTrendDto> result = dashboardService.getCashFlowTrend(USER_ID);

            CashFlowTrendDto march = result.stream().filter(t -> t.month() == 3 && t.year() == 2026).findFirst().orElseThrow();
            assertEquals(new BigDecimal(AMOUNT), march.income());
            assertEquals(new BigDecimal("50.00"), march.expense());
        }
    }

    @Nested
    @DisplayName("getYtdSummary")
    class GetYtdSummaryTests {
        @Test
        @DisplayName("should return summary for current year")
        void shouldReturnYtd() {
            int year = 2026;
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.INCOME))).thenReturn(new BigDecimal("10000.00"));
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.EXPENSE))).thenReturn(new BigDecimal("8000.00"));

            YtdSummaryDto result = dashboardService.getYtdSummary(USER_ID, year);

            assertEquals(new BigDecimal("10000.00"), result.totalIncome());
            assertEquals(new BigDecimal("2000.00"), result.netSavings());
            assertEquals(0, new BigDecimal("20.0000").compareTo(result.avgSavingsRate()));
        }

        @Test
        @DisplayName("bug regression: the current year's summary must stop at today, not run through "
                + "Dec 31 (PF-826) -- dead code left over from an incomplete LocalDate.now()-to-"
                + "OffsetDateTime refactor meant \"YTD\" for the current year silently included months "
                + "that haven't happened yet")
        void shouldCapCurrentYearAtToday() {
            int currentYear = LocalDate.now().getYear();
            ArgumentCaptor<OffsetDateTime> endCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.INCOME))).thenReturn(BigDecimal.ZERO);
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.EXPENSE))).thenReturn(BigDecimal.ZERO);

            dashboardService.getYtdSummary(USER_ID, currentYear);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), any(), endCaptor.capture(), eq(TransactionType.INCOME));
            assertEquals(LocalDate.now(), endCaptor.getValue().toLocalDate());
        }

        @Test
        @DisplayName("bug regression: a past year's end boundary must be an exact multiple of "
                + "1000 nanoseconds (PF-828) -- ZonedDateTime.of(year, 12, 31, 23, 59, 59, "
                + "999_999_999, UTC) is finer than Postgres's microsecond-resolution timestamptz, "
                + "which rounds the 9-digit nanosecond value up to midnight of the following day: "
                + "confirmed live, '2024-12-31 23:59:59.999999999+00'::timestamptz literally "
                + "evaluates to '2025-01-01 00:00:00+00', silently pulling a Jan-1-next-year "
                + "transaction into the prior year's total")
        void shouldNotUseSubMicrosecondPrecisionForPastYearEndBoundary() {
            int year = 2024;
            ArgumentCaptor<OffsetDateTime> endCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.INCOME))).thenReturn(BigDecimal.ZERO);
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.EXPENSE))).thenReturn(BigDecimal.ZERO);

            dashboardService.getYtdSummary(USER_ID, year);

            verify(transactionReportRepository).getSumByDateRange(eq(USER_ID), any(), endCaptor.capture(), eq(TransactionType.INCOME));
            OffsetDateTime end = endCaptor.getValue();
            assertEquals(year, end.getYear());
            assertEquals(0, end.getNano() % 1000,
                    "end boundary's nanosecond component must be a whole number of microseconds");
        }

        @Test
        @DisplayName("should return zeros for future year")
        void shouldHandleFutureYear() {
            YtdSummaryDto result = dashboardService.getYtdSummary(USER_ID, 2030);

            assertEquals(2030, result.year());
            assertEquals(BigDecimal.ZERO, result.totalIncome());
        }

        @Test
        @DisplayName("should handle year in past correctly")
        void shouldHandlePastYear() {
            int year = 2020;
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.INCOME))).thenReturn(new BigDecimal(AMOUNT));
            when(transactionReportRepository.getSumByDateRange(eq(USER_ID), any(), any(), eq(TransactionType.EXPENSE))).thenReturn(new BigDecimal("50.00"));

            YtdSummaryDto result = dashboardService.getYtdSummary(USER_ID, year);

            assertEquals(year, result.year());
            assertEquals(new BigDecimal(AMOUNT), result.totalIncome());
        }
    }

    @Nested
    @DisplayName("getActionItems")
    class GetActionItemsTests {
        @Test
        @DisplayName("should include transfer and uncategorized review actions")
        void shouldReturnActions() {
            when(transactionService.findPotentialTransfers(USER_ID)).thenReturn(List.of(new TransferSuggestionDto(null, null, 0.9)));
            when(transactionReportRepository.getUncategorizedExpenseTotals(USER_ID)).thenReturn(new BigDecimal("150.00"));

            List<ActionItemDto> result = dashboardService.getActionItems(USER_ID);

            assertEquals(2, result.size());
            assertTrue(result.stream().anyMatch(a -> a.type() == ActionItemDto.ActionType.TRANSFER_REVIEW));
            assertTrue(result.stream().anyMatch(a -> a.type() == ActionItemDto.ActionType.UNCATEGORIZED));
        }

        @Test
        @DisplayName("bug regression: uncategorized route must use the 'categoryName' query param, "
                + "not 'category' -- TransactionsComponent.hydrateFromParams() only reads "
                + "'categoryName' off the URL, so the old route silently failed to filter anything "
                + "and the component's own URL-sync effect immediately wiped the unrecognized "
                + "'category=null' param back off the URL on load")
        void shouldUseCategoryNameQueryParamForUncategorizedRoute() {
            when(transactionService.findPotentialTransfers(USER_ID)).thenReturn(Collections.emptyList());
            when(transactionReportRepository.getUncategorizedExpenseTotals(USER_ID)).thenReturn(new BigDecimal("150.00"));

            List<ActionItemDto> result = dashboardService.getActionItems(USER_ID);

            ActionItemDto uncategorized = result.stream()
                    .filter(a -> a.type() == ActionItemDto.ActionType.UNCATEGORIZED)
                    .findFirst()
                    .orElseThrow();
            assertEquals("/transactions?categoryName=null", uncategorized.route());
        }

        @Test
        @DisplayName("bug regression: UNCATEGORIZED item's count must be a real transaction count, "
                + "not the dollar sum truncated to a long (PF-825) -- confirmed live, this displayed "
                + "as \"425239 unresolved items\" in the real app for a $425,239.61 uncategorized total")
        void shouldReturnRealCountNotDollarSumForUncategorizedItem() {
            when(transactionService.findPotentialTransfers(USER_ID)).thenReturn(Collections.emptyList());
            when(transactionReportRepository.getUncategorizedExpenseTotals(USER_ID)).thenReturn(new BigDecimal("425239.61"));
            when(transactionReportRepository.getUncategorizedExpenseCount(USER_ID)).thenReturn(2935L);

            List<ActionItemDto> result = dashboardService.getActionItems(USER_ID);

            ActionItemDto uncategorized = result.stream()
                    .filter(a -> a.type() == ActionItemDto.ActionType.UNCATEGORIZED)
                    .findFirst()
                    .orElseThrow();
            assertEquals(2935L, uncategorized.count());
        }

        @Test
        @DisplayName("should return empty list if no actions needed")
        void shouldReturnEmpty() {
            when(transactionService.findPotentialTransfers(USER_ID)).thenReturn(Collections.emptyList());
            when(transactionReportRepository.getUncategorizedExpenseTotals(USER_ID)).thenReturn(BigDecimal.ZERO);

            List<ActionItemDto> result = dashboardService.getActionItems(USER_ID);

            assertTrue(result.isEmpty());
        }
    }
}

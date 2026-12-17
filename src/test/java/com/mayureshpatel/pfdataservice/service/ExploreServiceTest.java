package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.report.explore.DateWindow;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreCompare;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreFilter;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreGroupBy;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreMeasure;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreResultDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreRowDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreSide;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreTrendDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.TrendGranularity;
import com.mayureshpatel.pfdataservice.repository.transaction.ExploreRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.ExploreRepository.ExploreRowData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ExploreService Unit Tests")
class ExploreServiceTest {

    private static final Long USER_ID = 1L;
    private static final String FIFTY = "50.00";
    private static final String FOOD = "Food";
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 25);
    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate JAN_31 = LocalDate.of(2026, 1, 31);
    private static final String AMOUNT_300 = "300.00";
    private static final String AMOUNT_100 = "100.00";
    private static final String AMOUNT_50 = FIFTY;
    private static final String DAY_2026_01_01 = "2026-01-01";
    private static final String AMOUNT_80 = "80.00";
    private static final String AMOUNT_10 = "10.00";
    private static final String DAY_2025_03_01 = "2025-03-01";
    private static final String DAY_2026_03_01 = "2026-03-01";
    private static final ExploreFilter NO_FILTER = ExploreFilter.none();

    @Mock private ExploreRepository repository;

    @InjectMocks private ExploreService service;

    private static ExploreRowData data(String key, String label, String income, String expense, long incomeCount, long expenseCount) {
        return new ExploreRowData(key, label, new BigDecimal(income), new BigDecimal(expense), incomeCount, expenseCount);
    }

    @Test
    @DisplayName("refunds net spending, are counted, and leave the average purchase unchanged (PF-1039)")
    void shouldReportRefundsAlongsideNetSpending() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of(
                new ExploreRowData("5", FOOD, BigDecimal.ZERO, new BigDecimal("250.00"), 0, 2, new BigDecimal(FIFTY), 1)));

        ExploreResultDto spending = run(ExploreMeasure.SPENDING, null, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);
        ExploreResultDto average = run(ExploreMeasure.AVERAGE, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);
        ExploreResultDto income = run(ExploreMeasure.INCOME, null, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);

        assertValue("250.00", spending.total());
        assertValue(FIFTY, spending.refunded());
        assertValue(FIFTY, only(spending).refunded());
        assertEquals(3, spending.totalCount());
        assertEquals(1, spending.refundCount());
        assertEquals(0, income.refundCount());
        assertValue("150.00", average.total());
        assertValue("0", income.total());
        assertValue("0", income.refunded());
    }

    @Test
    @DisplayName("the Average measure counts purchases only, so a refund-only group has neither a count nor an average (PF-1041)")
    void shouldCountPurchasesOnlyForTheAverage() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of(
                new ExploreRowData("5", FOOD, BigDecimal.ZERO, new BigDecimal("250.00"), 0, 2, new BigDecimal(FIFTY), 1),
                new ExploreRowData("6", "Travel", BigDecimal.ZERO, new BigDecimal("-30.00"), 0, 0, new BigDecimal("30.00"), 1)));

        ExploreResultDto average = run(ExploreMeasure.AVERAGE, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);
        ExploreResultDto count = run(ExploreMeasure.COUNT, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);

        ExploreRowDto food = only(average);
        assertEquals(FOOD, food.label());
        assertEquals(2, food.count());
        assertValue("150.00", food.value());
        assertEquals(2, average.totalCount());
        assertEquals(2, count.rows().size());
        assertEquals(4, count.totalCount());
    }

    private ExploreResultDto run(ExploreMeasure measure, ExploreSide side, ExploreGroupBy groupBy, ExploreCompare compare) {
        return service.explore(USER_ID, measure, side, groupBy, JAN_1, JAN_31, compare, NO_FILTER, TODAY);
    }

    private ExploreRowDto only(ExploreResultDto result) {
        assertEquals(1, result.rows().size());
        return result.rows().get(0);
    }

    private void assertValue(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private void stubOneCategory() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any()))
                .thenReturn(List.of(data("5", FOOD, AMOUNT_300, AMOUNT_100, 3, 2)));
    }

    @Test
    @DisplayName("should compute spending, income, count and average from income, expense and counts")
    void shouldComputeEachMeasure() {
        stubOneCategory();

        assertValue(AMOUNT_100, only(run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE)).value());
        assertValue(AMOUNT_300, only(run(ExploreMeasure.INCOME, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE)).value());
        assertValue("2", only(run(ExploreMeasure.COUNT, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE)).value());
        assertValue("3", only(run(ExploreMeasure.COUNT, ExploreSide.INCOME, ExploreGroupBy.CATEGORY, ExploreCompare.NONE)).value());
        assertValue(AMOUNT_50, only(run(ExploreMeasure.AVERAGE, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE)).value());
        assertValue(AMOUNT_100, only(run(ExploreMeasure.AVERAGE, ExploreSide.INCOME, ExploreGroupBy.CATEGORY, ExploreCompare.NONE)).value());
    }

    @Test
    @DisplayName("should compute net and savings rate over time")
    void shouldComputeNetAndSavingsRateOverTime() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any()))
                .thenReturn(List.of(data(DAY_2026_01_01, DAY_2026_01_01, AMOUNT_300, AMOUNT_100, 3, 2)));

        ExploreRowDto net = only(run(ExploreMeasure.NET, ExploreSide.SPENDING, ExploreGroupBy.MONTH, ExploreCompare.NONE));
        ExploreRowDto rate = only(run(ExploreMeasure.SAVINGS_RATE, ExploreSide.SPENDING, ExploreGroupBy.MONTH, ExploreCompare.NONE));

        assertValue("200.00", net.value());
        assertValue("66.67", rate.value());
    }

    @Test
    @DisplayName("should return a null savings rate when income is zero")
    void shouldReturnNullSavingsRateWithoutIncome() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any()))
                .thenReturn(List.of(data(DAY_2026_01_01, DAY_2026_01_01, "0.00", AMOUNT_50, 0, 1)));

        ExploreResultDto result = run(ExploreMeasure.SAVINGS_RATE, ExploreSide.SPENDING, ExploreGroupBy.MONTH, ExploreCompare.NONE);

        assertNull(only(result).value());
        assertNull(result.total());
    }

    @Test
    @DisplayName("should reject Net and Savings rate for a non-time grouping")
    void shouldRejectTimeOnlyMeasuresForOtherGroupings() {
        assertThrows(IllegalArgumentException.class,
                () -> run(ExploreMeasure.NET, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> run(ExploreMeasure.SAVINGS_RATE, ExploreSide.SPENDING, ExploreGroupBy.MERCHANT, ExploreCompare.NONE));
    }

    @Test
    @DisplayName("should join comparison rows by key, including keys only in the comparison")
    void shouldJoinComparisonRowsByKey() {
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.CATEGORY), any(), any())).thenReturn(
                List.of(data("1", "A", "0", AMOUNT_100, 0, 1), data("2", "B", "0", AMOUNT_50, 0, 1)),
                List.of(data("1", "A", "0", AMOUNT_80, 0, 1), data("3", "C", "0", "40.00", 0, 1)));

        ExploreResultDto result = run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.PREVIOUS_PERIOD);

        assertEquals(List.of("A", "B", "C"), result.rows().stream().map(ExploreRowDto::label).toList());
        assertValue(AMOUNT_80, result.rows().get(0).comparisonValue());
        assertValue("0", result.rows().get(1).comparisonValue());
        assertValue("0", result.rows().get(2).value());
        assertValue("40.00", result.rows().get(2).comparisonValue());
        assertValue("150.00", result.total());
        assertValue("120.00", result.comparisonTotal());
    }

    @Test
    @DisplayName("should compare the same elapsed days for a period in progress and say so")
    void shouldCompareSameElapsedDaysForPeriodInProgress() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of());

        ExploreResultDto result = service.explore(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY,
                JAN_1, LocalDate.of(2026, 12, 31), ExploreCompare.SAME_DAYS_LAST_YEAR, NO_FILTER, TODAY);

        assertTrue(result.inProgress());
        assertEquals(LocalDate.of(2025, 1, 1), result.comparisonStart());
        assertEquals(LocalDate.of(2025, 10, 25), result.comparisonEnd());
        assertEquals("same days last year (Jan 1 to Oct 25, 2025)", result.comparisonLabel());
        ArgumentCaptor<DateWindow> windows = ArgumentCaptor.forClass(DateWindow.class);
        verify(repository, org.mockito.Mockito.times(2)).findGroups(eq(USER_ID), any(), any(), windows.capture());
        assertEquals(windows.getAllValues().get(0).end().toLocalDate(), LocalDate.of(2026, 10, 26));
    }

    @Test
    @DisplayName("should omit rows with no activity on the chosen side")
    void shouldOmitRowsWithoutActivityOnTheChosenSide() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(
                List.of(data("1", "A", "0", AMOUNT_10, 0, 1), data("2", "B", "500.00", "0", 1, 0)));

        ExploreResultDto spending = run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);
        ExploreResultDto income = run(ExploreMeasure.INCOME, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);

        assertEquals(List.of("A"), spending.rows().stream().map(ExploreRowDto::label).toList());
        assertEquals(List.of("B"), income.rows().stream().map(ExploreRowDto::label).toList());
    }

    @Test
    @DisplayName("should report the excluded count and the transaction total")
    void shouldReportExcludedCount() {
        stubOneCategory();
        when(repository.countExcluded(eq(USER_ID), any(), any())).thenReturn(38L);

        ExploreResultDto result = run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);

        assertEquals(38L, result.excludedCount());
        assertEquals(2L, result.totalCount());
        assertNull(result.comparisonStart());
        assertNull(result.comparisonLabel());
    }

    @Test
    @DisplayName("should not double count a transaction that carries two tags in the total")
    void shouldNotDoubleCountTagsInTheTotal() {
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.TAG), any(), any())).thenReturn(
                List.of(data("1", "Vacation", "0", AMOUNT_100, 0, 1), data("2", "Work", "0", AMOUNT_100, 0, 1)));
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.ACCOUNT), any(), any())).thenReturn(
                List.of(data("9", "Checking", "0", AMOUNT_100, 0, 1)));

        ExploreResultDto result = run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.TAG, ExploreCompare.NONE);

        assertEquals(2, result.rows().size());
        assertValue(AMOUNT_100, result.total());
        assertEquals(1L, result.totalCount());
    }

    @Test
    @DisplayName("should sort rows by value, largest first, with empty values last")
    void shouldSortByValueDescending() {
        when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of(
                data("1", "Small", "0", AMOUNT_10, 0, 1), data("2", "Big", "0", "90.00", 0, 1), data("3", "Mid", "0", AMOUNT_50, 0, 1)));

        ExploreResultDto result = run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.CATEGORY, ExploreCompare.NONE);

        assertEquals(List.of("Big", "Mid", "Small"), result.rows().stream().map(ExploreRowDto::label).toList());
    }

    @Test
    @DisplayName("should name time buckets for people")
    void shouldNameTimeBuckets() {
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.MONTH), any(), any()))
                .thenReturn(List.of(data(DAY_2026_03_01, DAY_2026_03_01, "0", AMOUNT_10, 0, 1)));
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.DAY_OF_WEEK), any(), any()))
                .thenReturn(List.of(data("3", "3", "0", AMOUNT_10, 0, 1)));
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.WEEK), any(), any()))
                .thenReturn(List.of(data("2026-03-02", "2026-03-02", "0", AMOUNT_10, 0, 1)));

        assertEquals("Mar 2026", only(run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.MONTH, ExploreCompare.NONE)).label());
        assertEquals("Wednesday", only(run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.DAY_OF_WEEK, ExploreCompare.NONE)).label());
        assertEquals("Week of Mar 2, 2026", only(run(ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.WEEK, ExploreCompare.NONE)).label());
    }

    @Test
    @DisplayName("should line a month up with the same month last year when comparing same days last year")
    void shouldAlignMonthsWithTheSameMonthLastYear() {
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.MONTH), any(), any())).thenReturn(
                List.of(data(DAY_2026_03_01, DAY_2026_03_01, "0", AMOUNT_100, 0, 1)),
                List.of(data(DAY_2025_03_01, DAY_2025_03_01, "0", AMOUNT_80, 0, 1)));

        ExploreResultDto result = service.explore(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.MONTH,
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), ExploreCompare.SAME_DAYS_LAST_YEAR, NO_FILTER, TODAY);

        assertValue(AMOUNT_80, only(result).comparisonValue());
    }

    @Test
    @DisplayName("should compare a month with the whole month of the previous period, not a shifted slice")
    void shouldComparePreviousPeriodByWholeMonths() {
        when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.MONTH), any(), any())).thenReturn(
                List.of(data(DAY_2026_01_01, DAY_2026_01_01, "0", AMOUNT_100, 0, 1)),
                List.of(data(DAY_2025_03_01, DAY_2025_03_01, "0", "60.00", 0, 1)));

        ExploreResultDto result = service.explore(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, ExploreGroupBy.MONTH,
                JAN_1, LocalDate.of(2026, 12, 31), ExploreCompare.PREVIOUS_PERIOD, NO_FILTER, TODAY);

        assertValue(AMOUNT_100, result.rows().get(0).value());
        assertValue("60.00", result.rows().get(0).comparisonValue());
        assertEquals(LocalDate.of(2025, 3, 1), result.comparisonStart());
    }

    @org.junit.jupiter.api.Nested
    @DisplayName("trend")
    class TrendTests {

        private ExploreTrendDto trend(ExploreMeasure measure, LocalDate start, LocalDate end, ExploreCompare compare) {
            return service.trend(USER_ID, measure, ExploreSide.SPENDING, start, end, compare, NO_FILTER, TODAY);
        }

        @Test
        @DisplayName("should choose day, week and month buckets by window length")
        void shouldChooseGranularity() {
            when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of());

            trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), ExploreCompare.NONE);
            trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), ExploreCompare.NONE);
            trend(ExploreMeasure.SPENDING, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), ExploreCompare.NONE);

            verify(repository).findGroups(eq(USER_ID), eq(ExploreGroupBy.DAY), any(), any());
            verify(repository).findGroups(eq(USER_ID), eq(ExploreGroupBy.WEEK), any(), any());
            verify(repository).findGroups(eq(USER_ID), eq(ExploreGroupBy.MONTH), any(), any());
        }

        @Test
        @DisplayName("should return the granularity it chose, including for a single bucket")
        void shouldReturnGranularity() {
            when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of());

            ExploreTrendDto shortRange = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), ExploreCompare.NONE);
            ExploreTrendDto mediumRange = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), ExploreCompare.NONE);
            ExploreTrendDto longRange = trend(ExploreMeasure.SPENDING, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), ExploreCompare.NONE);
            ExploreTrendDto singleMonth = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), ExploreCompare.NONE);
            ExploreTrendDto singleDay = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 5), ExploreCompare.NONE);

            assertEquals(TrendGranularity.DAY, shortRange.granularity());
            assertEquals(TrendGranularity.WEEK, mediumRange.granularity());
            assertEquals(TrendGranularity.MONTH, longRange.granularity());
            assertEquals(TrendGranularity.DAY, singleMonth.granularity());
            assertEquals(1, singleDay.current().size());
            assertEquals(TrendGranularity.DAY, singleDay.granularity());
        }

        @Test
        @DisplayName("should report a single month bucket as month")
        void shouldReportSingleMonthBucketAsMonth() {
            when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of());

            ExploreTrendDto result = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 3), ExploreCompare.NONE);

            assertEquals(TrendGranularity.MONTH, result.granularity());
            assertEquals(4, result.current().size());
        }

        @Test
        @DisplayName("should reject a year 0002 start before touching the repository")
        void shouldRejectYear0002() {
            assertThrows(IllegalArgumentException.class, () -> trend(ExploreMeasure.SPENDING, LocalDate.of(2, 1, 1), JAN_31, ExploreCompare.NONE));
            verifyNoInteractions(repository);
        }

        @Test
        @DisplayName("should zero-fill empty buckets and compute the measure per bucket")
        void shouldZeroFillAndComputeMeasure() {
            when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.WEEK), any(), any())).thenReturn(List.of(
                    data("2026-01-05", "2026-01-05", "0", AMOUNT_100, 0, 1),
                    data("2026-02-02", "2026-02-02", "0", FIFTY, 0, 1)));

            ExploreTrendDto result = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 8), ExploreCompare.NONE);

            assertEquals(5, result.current().size());
            assertEquals(LocalDate.of(2026, 1, 5), result.current().get(0).start());
            assertValue(AMOUNT_100, result.current().get(0).value());
            assertValue("0", result.current().get(1).value());
            assertValue(FIFTY, result.current().get(4).value());
            assertTrue(result.comparison().isEmpty());
        }

        @Test
        @DisplayName("should flag the bucket still in progress as partial")
        void shouldFlagPartialBucket() {
            when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of());

            ExploreTrendDto result = trend(ExploreMeasure.SPENDING, JAN_1, LocalDate.of(2026, 12, 31), ExploreCompare.NONE);

            assertEquals(10, result.current().size());
            assertTrue(result.current().get(9).partial());
            assertFalse(result.current().get(8).partial());
        }

        @Test
        @DisplayName("should line the comparison buckets up by position")
        void shouldAlignComparisonByIndex() {
            when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.MONTH), any(), any())).thenReturn(
                    List.of(data("2026-01-01", "2026-01-01", "0", AMOUNT_100, 0, 1)),
                    List.of(data("2025-01-01", "2025-01-01", "0", "80.00", 0, 1)));

            ExploreTrendDto result = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30), ExploreCompare.SAME_DAYS_LAST_YEAR);

            assertEquals(6, result.current().size());
            assertEquals(6, result.comparison().size());
            assertValue("80.00", result.comparison().get(0).value());
            assertEquals(LocalDate.of(2025, 1, 1), result.comparison().get(0).start());
        }

        @Test
        @DisplayName("should build weekly comparison buckets on the same weekday as the current ones")
        void shouldAlignWeeklyComparison() {
            when(repository.findGroups(eq(USER_ID), eq(ExploreGroupBy.WEEK), any(), any())).thenReturn(List.of(), List.of());

            ExploreTrendDto result = trend(ExploreMeasure.SPENDING, LocalDate.of(2026, 7, 27), LocalDate.of(2026, 10, 25),
                    ExploreCompare.SAME_DAYS_LAST_YEAR);

            assertEquals(13, result.current().size());
            assertEquals(13, result.comparison().size());
            assertEquals(LocalDate.of(2025, 7, 28), result.comparison().get(0).start());
            assertEquals(LocalDate.of(2025, 10, 20), result.comparison().get(12).start());
        }

        @Test
        @DisplayName("should give a savings rate bucket without income no value")
        void shouldLeaveSavingsRateEmptyWithoutIncome() {
            when(repository.findGroups(eq(USER_ID), any(), any(), any())).thenReturn(List.of());

            ExploreTrendDto result = trend(ExploreMeasure.SAVINGS_RATE, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), ExploreCompare.NONE);

            assertTrue(result.current().stream().allMatch(b -> b.value() == null));
        }

        @Test
        @DisplayName("should pass the filters to the repository")
        void shouldFollowTheFilters() {
            ExploreFilter filter = new ExploreFilter(List.of(1L), 7L, false, null, false, null, false, null, null);
            when(repository.findGroups(eq(USER_ID), any(), eq(filter), any())).thenReturn(List.of());

            service.trend(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31),
                    ExploreCompare.NONE, filter, TODAY);

            verify(repository).findGroups(eq(USER_ID), any(), eq(filter), any());
        }
    }

    @org.junit.jupiter.api.Nested
    @DisplayName("transactions")
    class TransactionsTests {

        @Test
        @DisplayName("should list expenses for spending, income for income, and both for net")
        void shouldChooseTypesByMeasure() {
            when(repository.findTransactions(eq(USER_ID), any(), any(), any(), any()))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));

            service.transactions(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, JAN_1, JAN_31, NO_FILTER, 0, 20, TODAY);
            service.transactions(USER_ID, ExploreMeasure.INCOME, ExploreSide.SPENDING, JAN_1, JAN_31, NO_FILTER, 0, 20, TODAY);
            service.transactions(USER_ID, ExploreMeasure.NET, ExploreSide.SPENDING, JAN_1, JAN_31, NO_FILTER, 0, 20, TODAY);
            service.transactions(USER_ID, ExploreMeasure.COUNT, ExploreSide.INCOME, JAN_1, JAN_31, NO_FILTER, 0, 20, TODAY);

            verify(repository).findTransactions(eq(USER_ID), any(), any(), eq(List.of("EXPENSE", "REFUND")), any());
            verify(repository, org.mockito.Mockito.times(2)).findTransactions(eq(USER_ID), any(), any(), eq(List.of("INCOME")), any());
            verify(repository).findTransactions(eq(USER_ID), any(), any(), eq(List.of("EXPENSE", "REFUND", "INCOME")), any());
        }

        @Test
        @DisplayName("should cap the page size at 100 and never go below 1")
        void shouldCapThePageSize() {
            when(repository.findTransactions(eq(USER_ID), any(), any(), any(), any()))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));

            service.transactions(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, JAN_1, JAN_31, NO_FILTER, 0, 5000, TODAY);
            service.transactions(USER_ID, ExploreMeasure.SPENDING, ExploreSide.SPENDING, JAN_1, JAN_31, NO_FILTER, 0, 0, TODAY);

            ArgumentCaptor<org.springframework.data.domain.Pageable> pages = ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
            verify(repository, org.mockito.Mockito.times(2)).findTransactions(eq(USER_ID), any(), any(), any(), pages.capture());
            assertEquals(100, pages.getAllValues().get(0).getPageSize());
            assertEquals(1, pages.getAllValues().get(1).getPageSize());
        }
    }
}

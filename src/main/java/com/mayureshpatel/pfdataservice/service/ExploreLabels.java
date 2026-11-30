package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreCompare;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreGroupBy;
import lombok.NoArgsConstructor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class ExploreLabels {

    private static final int WEEKS_IN_YEAR = 52;
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    public static String label(ExploreGroupBy groupBy, String key, String rawLabel) {
        if (key == null) {
            return rawLabel;
        }
        return switch (groupBy) {
            case MONTH -> MONTH.format(LocalDate.parse(key));
            case WEEK -> "Week of " + DAY.format(LocalDate.parse(key));
            case DAY -> DAY.format(LocalDate.parse(key));
            case DAY_OF_WEEK -> DayOfWeek.of(Integer.parseInt(key)).getDisplayName(TextStyle.FULL, Locale.US);
            default -> rawLabel;
        };
    }

    public static String comparisonKey(ExploreGroupBy groupBy, String key, ExploreCompare compare, long days) {
        if (key == null || !groupBy.isTime()) {
            return key;
        }
        LocalDate date = LocalDate.parse(key);
        LocalDate shifted = compare == ExploreCompare.SAME_DAYS_LAST_YEAR ? date.minusYears(1) : date.minusDays(days);
        return switch (groupBy) {
            case MONTH -> shifted.withDayOfMonth(1).toString();
            case WEEK -> shifted.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
            default -> shifted.toString();
        };
    }

    public static String comparisonKey(ExploreGroupBy groupBy, String key, ExploreCompare compare, long days, int buckets) {
        if (key == null || (groupBy != ExploreGroupBy.MONTH && groupBy != ExploreGroupBy.WEEK)) {
            return comparisonKey(groupBy, key, compare, days);
        }
        LocalDate date = LocalDate.parse(key);
        boolean month = groupBy == ExploreGroupBy.MONTH;
        if (compare == ExploreCompare.SAME_DAYS_LAST_YEAR) {
            return month ? date.minusYears(1).withDayOfMonth(1).toString() : date.minusWeeks(WEEKS_IN_YEAR).toString();
        }
        return month ? date.minusMonths(buckets).withDayOfMonth(1).toString() : date.minusWeeks(buckets).toString();
    }
}

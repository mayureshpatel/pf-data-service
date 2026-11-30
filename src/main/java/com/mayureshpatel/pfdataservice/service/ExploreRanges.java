package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.report.explore.DateWindow;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreCompare;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreGroupBy;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class ExploreRanges {

    private static final int WEEKS_IN_YEAR = 52;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final DateTimeFormatter DAY_WITH_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    public record ResolvedRanges(DateWindow current, DateWindow comparison, String comparisonLabel, boolean inProgress) {
    }

    public static ResolvedRanges resolve(LocalDate startDate, LocalDate endDate, ExploreCompare compare, LocalDate today) {
        return resolve(startDate, endDate, compare, today, null);
    }

    public static ResolvedRanges resolve(LocalDate startDate, LocalDate endDate, ExploreCompare compare, LocalDate today, ExploreGroupBy unit) {
        boolean inProgress = endDate.isAfter(today);
        LocalDate lastDay = inProgress ? today : endDate;
        if (lastDay.isBefore(startDate)) {
            DateWindow empty = new DateWindow(startOfDay(startDate), startOfDay(startDate));
            return new ResolvedRanges(empty, null, null, inProgress);
        }

        DateWindow current = new DateWindow(startOfDay(startDate), startOfDay(lastDay.plusDays(1)));
        if (compare == null || compare == ExploreCompare.NONE) {
            return new ResolvedRanges(current, null, null, inProgress);
        }

        LocalDate[] bounds = comparisonBounds(compare, startDate, lastDay, unit);
        DateWindow comparison = new DateWindow(startOfDay(bounds[0]), startOfDay(bounds[1].plusDays(1)));
        return new ResolvedRanges(current, comparison, label(compare, bounds[0], bounds[1]), inProgress);
    }

    private static LocalDate[] comparisonBounds(ExploreCompare compare, LocalDate startDate, LocalDate lastDay, ExploreGroupBy unit) {
        if (unit == ExploreGroupBy.MONTH || unit == ExploreGroupBy.WEEK) {
            int buckets = ExploreBuckets.count(unit, startDate, lastDay);
            if (compare == ExploreCompare.PREVIOUS_PERIOD) {
                return unit == ExploreGroupBy.MONTH
                        ? new LocalDate[]{startDate.minusMonths(buckets), lastDay.minusMonths(buckets)}
                        : new LocalDate[]{startDate.minusWeeks(buckets), lastDay.minusWeeks(buckets)};
            }
            if (unit == ExploreGroupBy.WEEK) {
                return new LocalDate[]{startDate.minusWeeks(WEEKS_IN_YEAR), lastDay.minusWeeks(WEEKS_IN_YEAR)};
            }
        }
        long days = ChronoUnit.DAYS.between(startDate, lastDay) + 1;
        return compare == ExploreCompare.PREVIOUS_PERIOD
                ? new LocalDate[]{startDate.minusDays(days), startDate.minusDays(1)}
                : new LocalDate[]{startDate.minusYears(1), lastDay.minusYears(1)};
    }

    private static String label(ExploreCompare compare, LocalDate start, LocalDate last) {
        String name = compare == ExploreCompare.PREVIOUS_PERIOD ? "previous period" : "same days last year";
        return name + " (" + DAY.format(start) + " to " + DAY_WITH_YEAR.format(last) + ")";
    }

    private static OffsetDateTime startOfDay(LocalDate date) {
        return date.atStartOfDay().atOffset(ZoneOffset.UTC);
    }
}

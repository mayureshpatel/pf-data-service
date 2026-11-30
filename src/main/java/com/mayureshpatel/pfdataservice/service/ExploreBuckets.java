package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreGroupBy;
import lombok.NoArgsConstructor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class ExploreBuckets {

    private static final long DAILY_UP_TO_DAYS = 31;
    private static final long WEEKLY_UP_TO_DAYS = 92;

    public static ExploreGroupBy granularityFor(long days) {
        if (days <= DAILY_UP_TO_DAYS) {
            return ExploreGroupBy.DAY;
        }
        return days <= WEEKLY_UP_TO_DAYS ? ExploreGroupBy.WEEK : ExploreGroupBy.MONTH;
    }

    public static LocalDate bucketStart(ExploreGroupBy granularity, LocalDate date) {
        return switch (granularity) {
            case WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> date.withDayOfMonth(1);
            default -> date;
        };
    }

    public static LocalDate advance(ExploreGroupBy granularity, LocalDate first, int steps) {
        return switch (granularity) {
            case WEEK -> first.plusWeeks(steps);
            case MONTH -> first.plusMonths(steps);
            default -> first.plusDays(steps);
        };
    }

    public static int count(ExploreGroupBy granularity, LocalDate first, LocalDate last) {
        LocalDate start = bucketStart(granularity, first);
        int count = 0;
        while (!start.isAfter(last)) {
            count++;
            start = advance(granularity, bucketStart(granularity, first), count);
        }
        return count;
    }
}

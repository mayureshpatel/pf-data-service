package com.mayureshpatel.pfdataservice.dto.report.explore;

import com.fasterxml.jackson.annotation.JsonValue;

public enum TrendGranularity {
    DAY,
    WEEK,
    MONTH;

    @JsonValue
    public String json() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static TrendGranularity of(ExploreGroupBy groupBy) {
        return switch (groupBy) {
            case WEEK -> WEEK;
            case MONTH -> MONTH;
            default -> DAY;
        };
    }
}

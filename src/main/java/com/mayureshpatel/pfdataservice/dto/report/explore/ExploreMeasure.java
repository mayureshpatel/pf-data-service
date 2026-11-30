package com.mayureshpatel.pfdataservice.dto.report.explore;

public enum ExploreMeasure {
    SPENDING,
    INCOME,
    NET,
    SAVINGS_RATE,
    COUNT,
    AVERAGE;

    public boolean timeOnly() {
        return this == NET || this == SAVINGS_RATE;
    }
}

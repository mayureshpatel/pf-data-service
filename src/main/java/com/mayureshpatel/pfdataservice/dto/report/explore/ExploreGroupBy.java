package com.mayureshpatel.pfdataservice.dto.report.explore;

public enum ExploreGroupBy {
    CATEGORY,
    SUBCATEGORY,
    MERCHANT,
    ACCOUNT,
    TAG,
    MONTH,
    WEEK,
    DAY_OF_WEEK,
    DAY;

    public boolean isTime() {
        return this == MONTH || this == WEEK || this == DAY;
    }
}

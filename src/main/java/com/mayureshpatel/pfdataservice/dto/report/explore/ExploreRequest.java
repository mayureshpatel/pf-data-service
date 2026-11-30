package com.mayureshpatel.pfdataservice.dto.report.explore;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExploreRequest(
        @NotNull ExploreMeasure measure,
        ExploreSide side,
        @NotNull ExploreGroupBy groupBy,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        ExploreCompare compare,
        List<Long> accountIds,
        Long categoryId,
        Boolean uncategorized,
        Long merchantId,
        Boolean noMerchant,
        Long tagId,
        Boolean noTag,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        LocalDate today
) {

    public ExploreSide sideOrDefault() {
        return side == null ? ExploreSide.SPENDING : side;
    }

    public ExploreCompare compareOrDefault() {
        return compare == null ? ExploreCompare.NONE : compare;
    }

    public ExploreFilter toFilter() {
        return ExploreFilter.of(accountIds, categoryId, uncategorized, merchantId, noMerchant, tagId, noTag, minAmount, maxAmount);
    }
}

package com.mayureshpatel.pfdataservice.dto.report.explore;

import java.math.BigDecimal;
import java.util.List;

public record ExploreFilter(
        List<Long> accountIds,
        Long categoryId,
        boolean uncategorized,
        Long merchantId,
        boolean noMerchant,
        Long tagId,
        boolean noTag,
        BigDecimal minAmount,
        BigDecimal maxAmount
) {

    public static ExploreFilter none() {
        return new ExploreFilter(List.of(), null, false, null, false, null, false, null, null);
    }

    public static ExploreFilter of(List<Long> accountIds, Long categoryId, Boolean uncategorized, Long merchantId, Boolean noMerchant,
                                   Long tagId, Boolean noTag, BigDecimal minAmount, BigDecimal maxAmount) {
        return new ExploreFilter(
                accountIds == null ? List.of() : accountIds,
                categoryId, Boolean.TRUE.equals(uncategorized), merchantId, Boolean.TRUE.equals(noMerchant),
                tagId, Boolean.TRUE.equals(noTag), minAmount, maxAmount);
    }
}

package com.mayureshpatel.pfdataservice.dto.merchant;

import java.math.BigDecimal;

public record MerchantBreakdownDto(
        Long representativeMerchantId,
        String displayName,
        BigDecimal total,
        long transactionCount
) {
}

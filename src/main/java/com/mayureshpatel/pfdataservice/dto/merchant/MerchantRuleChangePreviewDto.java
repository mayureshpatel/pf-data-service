package com.mayureshpatel.pfdataservice.dto.merchant;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record MerchantRuleChangePreviewDto(
        Long transactionId,
        OffsetDateTime date,
        String description,
        BigDecimal amount,
        String accountName,
        MerchantDto merchant,
        MerchantRuleRefDto rule
) {
}

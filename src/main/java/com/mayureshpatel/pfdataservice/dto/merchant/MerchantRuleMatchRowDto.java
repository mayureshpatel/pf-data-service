package com.mayureshpatel.pfdataservice.dto.merchant;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record MerchantRuleMatchRowDto(
        Long transactionId,
        OffsetDateTime date,
        String description,
        BigDecimal amount,
        String accountName,
        MerchantDto currentMerchant,
        MerchantRuleVerdict verdict,
        List<MerchantRuleRefDto> otherRules,
        MerchantRuleRefDto winningRule
) {
}

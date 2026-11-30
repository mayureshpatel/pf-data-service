package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record MerchantRuleOverlapDto(
        MerchantRuleOverlapOutcome outcome,
        MerchantRuleOverlapReason reason,
        Long merchantId,
        String merchantName,
        MerchantRuleRefDto rule,
        int descriptionCount,
        int transactionCount,
        List<String> descriptions
) {

    public static final int MAX_DESCRIPTIONS = 5;

    public static final int MAX_LOSS_DESCRIPTIONS = 50;
}

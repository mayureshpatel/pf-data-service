package com.mayureshpatel.pfdataservice.dto.merchant;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

@Builder(toBuilder = true)
public record MerchantRuleDto(
        Long id,
        Long userId,
        List<String> keywords,
        MatchType matchType,
        Integer priority,
        MerchantDto merchant,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        Integer matchedDescriptionCount,
        Integer matchedTransactionCount,
        List<MerchantRuleOverlapDto> losses
) {
}

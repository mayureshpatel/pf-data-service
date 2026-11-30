package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record MerchantRuleRefDto(
        Long id,
        List<String> keywords,
        String merchantName,
        Integer priority
) {
}

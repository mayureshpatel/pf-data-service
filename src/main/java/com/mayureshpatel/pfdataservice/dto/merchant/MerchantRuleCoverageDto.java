package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record MerchantRuleCoverageDto(
        Long merchantId,
        List<String> coveredDescriptions,
        List<MerchantRuleRefDto> rules
) {
}

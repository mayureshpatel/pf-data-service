package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record MerchantRuleApplyResultDto(Long ruleId, Long merchantId, List<AppliedMerchantChangeDto> changes) {
}

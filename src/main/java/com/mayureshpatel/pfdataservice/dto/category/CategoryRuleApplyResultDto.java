package com.mayureshpatel.pfdataservice.dto.category;

import java.util.List;

public record CategoryRuleApplyResultDto(
        Long ruleId,
        Long categoryId,
        List<AppliedCategoryChangeDto> changes,
        List<Long> skippedTransactionIds
) {
}

package com.mayureshpatel.pfdataservice.dto.rule;

import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyResultDto;

public record CreateBothAndApplyResultDto(
        CategoryRuleApplyResultDto category,
        MerchantRuleApplyResultDto merchant
) {
}

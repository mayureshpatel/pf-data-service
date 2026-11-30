package com.mayureshpatel.pfdataservice.dto.rule;

import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record CreateBothAndApplyRequest(
        @NotNull @Valid CategoryRuleApplyRequest category,
        @NotNull @Valid MerchantRuleApplyRequest merchant
) {
}

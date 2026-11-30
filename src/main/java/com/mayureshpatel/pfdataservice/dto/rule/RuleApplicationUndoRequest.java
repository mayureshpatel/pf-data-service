package com.mayureshpatel.pfdataservice.dto.rule;

import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyResultDto;
import jakarta.validation.constraints.AssertTrue;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;

public record RuleApplicationUndoRequest(
        CategoryRuleApplyResultDto category,
        MerchantRuleApplyResultDto merchant
) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Provide a category result, a merchant result, or both.")
    public boolean isSomethingToUndo() {
        return category != null || merchant != null;
    }
}

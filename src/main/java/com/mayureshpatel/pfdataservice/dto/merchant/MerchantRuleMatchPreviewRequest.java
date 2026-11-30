package com.mayureshpatel.pfdataservice.dto.merchant;

import com.mayureshpatel.pfdataservice.domain.rule.MatchableRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record MerchantRuleMatchPreviewRequest(
        Long ruleId,

        @NotNull(message = "Keywords cannot be null.")
        @Size(max = MatchableRule.MAX_KEYWORDS, message = MatchableRule.MAX_KEYWORDS_MESSAGE)
        List<@NotBlank(message = "Keyword cannot be blank.")
             @Size(max = 255, message = "Keyword cannot exceed 255 characters.") String> keywords,

        MatchType matchType,

        @PositiveOrZero(message = "Priority must be a positive number or zero.")
        Integer priority,

        @PositiveOrZero(message = "Minimum amount must be a positive number or zero.")
        BigDecimal minAmount,

        @PositiveOrZero(message = "Maximum amount must be a positive number or zero.")
        BigDecimal maxAmount,

        Long merchantId
) {

}

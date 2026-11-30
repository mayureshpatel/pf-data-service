package com.mayureshpatel.pfdataservice.dto.merchant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.rule.MatchableRule;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record MerchantRuleApplyRule(
        @Positive(message = "Merchant ID must be a positive number.") Long merchantId,
        @Size(max = 255, message = "Merchant name must be less than 255 characters.") String newMerchantName,
        @NotEmpty(message = "At least one keyword is required.")
        @Size(max = MatchableRule.MAX_KEYWORDS, message = MatchableRule.MAX_KEYWORDS_MESSAGE)
        List<@NotBlank(message = "Keyword cannot be blank.")
        @Size(max = 255, message = "Keyword cannot exceed 255 characters.") String> keywords,
        MatchType matchType,
        @PositiveOrZero(message = "Priority must be a positive number or zero.") Integer priority,
        @PositiveOrZero(message = "Minimum amount must be a positive number or zero.") BigDecimal minAmount,
        @PositiveOrZero(message = "Maximum amount must be a positive number or zero.") BigDecimal maxAmount
) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Provide either a merchant or a new merchant name, not both and not neither.")
    public boolean isMerchantChosen() {
        boolean hasName = newMerchantName != null && !newMerchantName.isBlank();
        return (merchantId != null) != hasName;
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Minimum amount cannot exceed maximum amount.")
    public boolean isAmountRangeConsistent() {
        return minAmount == null || maxAmount == null || minAmount.compareTo(maxAmount) <= 0;
    }

    public MerchantRuleCreateRequest toCreateRequest(Long resolvedMerchantId) {
        return MerchantRuleCreateRequest.builder()
                .merchantId(resolvedMerchantId)
                .keywords(keywords)
                .matchType(matchType)
                .priority(priority)
                .minAmount(minAmount)
                .maxAmount(maxAmount)
                .build();
    }
}

package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Descriptions just linked to a merchant, to find which of them the merchant's saved rules already
 * win (PF-984, {@code POST /api/v1/merchant-rules/coverage}). The cap matches the look-alike check,
 * which runs on the same selection.
 *
 * @param merchantId   the merchant the descriptions were linked to; must be the caller's own
 * @param descriptions the raw descriptions, at most 5,000, each at most 255 characters
 */
public record MerchantRuleCoverageRequest(
        @NotNull(message = "Merchant id is required.")
        Long merchantId,
        @NotEmpty(message = "At least one description is required.")
        @Size(max = 5000, message = "No more than 5000 descriptions can be checked at once.")
        List<@NotNull(message = "Description cannot be null.")
        @Size(max = 255, message = "Description must be less than 255 characters.") String> descriptions
) {
}

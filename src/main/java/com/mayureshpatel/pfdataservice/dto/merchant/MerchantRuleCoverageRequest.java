package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record MerchantRuleCoverageRequest(
        @NotNull(message = "Merchant id is required.")
        Long merchantId,
        @NotEmpty(message = "At least one description is required.")
        @Size(max = 5000, message = "No more than 5000 descriptions can be checked at once.")
        List<@NotNull(message = "Description cannot be null.")
        @Size(max = 255, message = "Description must be less than 255 characters.") String> descriptions
) {
}

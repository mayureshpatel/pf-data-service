package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DescriptionLinkChangeDto(
        @NotBlank(message = "A normalized description is required.")
        @Size(max = 255, message = "Description must be less than 255 characters.")
        String normalizedDescription,
        Long previousMerchantId
) {
}

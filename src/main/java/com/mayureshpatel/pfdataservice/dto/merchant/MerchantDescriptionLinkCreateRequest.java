package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MerchantDescriptionLinkCreateRequest(
        @NotBlank(message = "Description cannot be blank.")
        @Size(max = 255, message = "Description must be less than 255 characters.")
        String description
) {
}

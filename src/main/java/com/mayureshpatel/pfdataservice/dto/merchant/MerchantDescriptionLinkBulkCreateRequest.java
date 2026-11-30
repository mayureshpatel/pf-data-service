package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record MerchantDescriptionLinkBulkCreateRequest(
        @NotEmpty(message = "At least one description is required.")
        @Size(max = 500, message = "No more than 500 descriptions can be linked at once.")
        List<@NotBlank(message = "Description cannot be blank.")
        @Size(max = 255, message = "Description must be less than 255 characters.") String> descriptions
) {
}

package com.mayureshpatel.pfdataservice.dto.transaction.recurring;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DismissPatternRequest(
        @NotBlank(message = "Pattern key cannot be blank.")
        @Size(max = 255, message = "Pattern key must be less than 255 characters.")
        String patternKey,
        @NotBlank(message = "Name cannot be blank.")
        @Size(max = 255, message = "Name must be less than 255 characters.")
        String name
) {
}

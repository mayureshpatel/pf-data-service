package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record MerchantSuggestionRequest(
        @NotNull(message = "Names are required.")
        @Size(max = 100, message = "No more than 100 names can be matched at once.")
        List<@NotNull(message = "Name cannot be null.") @Size(max = 255, message = "Name must be less than 255 characters.") String> names,
        @Min(value = 1, message = "Limit must be at least 1.")
        @Max(value = 20, message = "Limit must be at most 20.")
        Integer limit
) {
}

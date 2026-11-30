package com.mayureshpatel.pfdataservice.dto.account;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder(toBuilder = true)
public record AccountTypeCreateRequest(
        @NotNull(message = "Account type code cannot be null.")
        @Size(max = 20, message = "Account type code must be less than 20 characters.")
        String code,

        @NotNull(message = "Account type label cannot be null.")
        @Size(max = 50, message = "Account type label must be less than 50 characters.")
        String label,

        @Size(max = 50, message = "Account type icon must be less than 50 characters.")
        String icon,

        @Size(max = 20, message = "Account type color must be less than 20 characters.")
        String color,

        @NotNull(message = "Account type is asset cannot be null.")
        @JsonProperty("asset")
        boolean isAsset,

        @NotNull(message = "Account type sort order cannot be null.")
        @PositiveOrZero(message = "Account type sort order must be a positive number or zero.")
        Integer sortOrder,

        @NotNull(message = "Account type is active cannot be null.")
        @JsonProperty("active")
        boolean isActive) {
}

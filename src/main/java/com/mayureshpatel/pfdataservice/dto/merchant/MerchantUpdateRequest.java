package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

@Getter
@Builder(toBuilder = true)
@ToString
public class MerchantUpdateRequest {

    @NotNull(message = "Merchant ID cannot be null.")
    @Positive(message = "Merchant ID must be a positive number.")
    private final Long id;

    @NotBlank(message = "Merchant name cannot be blank.")
    @Size(max = 255, message = "Merchant name must be less than 255 characters.")
    private final String name;

    @Size(max = 120, message = "City must be less than 120 characters.")
    private final String city;

    @Size(max = 120, message = "State must be less than 120 characters.")
    private final String state;

    @Size(max = 20, message = "Postal code must be less than 20 characters.")
    private final String postalCode;

    @Size(max = 60, message = "Country must be less than 60 characters.")
    private final String country;

    public MerchantUpdateRequest() {
        this.id = null;
        this.name = null;
        this.city = null;
        this.state = null;
        this.postalCode = null;
        this.country = null;
    }

    public MerchantUpdateRequest(Long id, String name, String city, String state, String postalCode, String country) {
        this.id = id;
        this.name = name;
        this.city = city;
        this.state = state;
        this.postalCode = postalCode;
        this.country = country;
    }
}

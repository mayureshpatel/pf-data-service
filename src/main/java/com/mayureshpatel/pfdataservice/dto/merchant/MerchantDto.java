package com.mayureshpatel.pfdataservice.dto.merchant;

import lombok.Builder;

import java.util.List;

@Builder
public record MerchantDto(
        Long id,
        Long userId,
        String name,
        String city,
        String state,
        String postalCode,
        String country,
        int linkCount,
        int ruleCount,
        int transactionCount,
        List<String> similarNames
) {

    public MerchantDto {
        similarNames = similarNames == null ? List.of() : List.copyOf(similarNames);
    }
}

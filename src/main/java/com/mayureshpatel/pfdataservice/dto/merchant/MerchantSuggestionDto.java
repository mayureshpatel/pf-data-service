package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record MerchantSuggestionDto(
        String name,
        List<MerchantDto> merchants
) {
}

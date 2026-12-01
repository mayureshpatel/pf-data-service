package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record LookAlikeWarningDto(
        String groupName,
        List<String> words,
        List<String> missingWords,
        List<String> descriptions,
        List<MerchantDto> merchants,
        String nextToGroup
) {
}

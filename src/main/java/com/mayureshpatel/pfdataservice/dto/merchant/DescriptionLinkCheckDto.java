package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record DescriptionLinkCheckDto(
        Long merchantId,
        List<LookAlikeWarningDto> warnings
) {
}

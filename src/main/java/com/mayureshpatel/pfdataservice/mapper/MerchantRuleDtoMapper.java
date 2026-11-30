package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleDto;

public final class MerchantRuleDtoMapper {

    private MerchantRuleDtoMapper() {
    }

    public static MerchantRuleDto toDto(MerchantRule rule) {
        if (rule == null) return null;
        return new MerchantRuleDto(
                rule.getId(),
                rule.getUser() != null ? rule.getUser().getId() : null,
                rule.getKeywords(),
                rule.getMatchType(),
                rule.getPriority(),
                MerchantDtoMapper.toDto(rule.getMerchant()),
                rule.getMinAmount(),
                rule.getMaxAmount(),
                null,
                null,
                null
        );
    }
}

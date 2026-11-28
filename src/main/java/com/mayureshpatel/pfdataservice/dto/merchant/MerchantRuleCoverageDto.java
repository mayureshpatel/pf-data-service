package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

/**
 * Which of the given descriptions the merchant's saved rules already win (PF-984): for each, the
 * first rule in rule order that matches it (as import picks one) points at this merchant.
 *
 * @param merchantId           the merchant checked
 * @param coveredDescriptions  the covered descriptions, in request order, without repeats
 * @param rules                the merchant's rules that win them, in rule order
 */
public record MerchantRuleCoverageDto(
        Long merchantId,
        List<String> coveredDescriptions,
        List<MerchantRuleRefDto> rules
) {
}

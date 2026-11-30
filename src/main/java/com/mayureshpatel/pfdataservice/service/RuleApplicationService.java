package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.rule.CreateBothAndApplyRequest;
import com.mayureshpatel.pfdataservice.dto.rule.CreateBothAndApplyResultDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RuleApplicationService {

    private final CategoryRuleService categoryRuleService;
    private final MerchantRuleService merchantRuleService;

    @Transactional
    public CreateBothAndApplyResultDto createBothAndApply(Long userId, CreateBothAndApplyRequest request) {
        CategoryRuleApplyResultDto category = categoryRuleService.createAndApply(userId, request.category());
        MerchantRuleApplyResultDto merchant = merchantRuleService.createAndApply(userId, request.merchant());
        return new CreateBothAndApplyResultDto(category, merchant);
    }
}

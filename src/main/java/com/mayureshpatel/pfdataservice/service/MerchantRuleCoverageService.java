package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCoverageDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCoverageRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleRefDto;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.service.ImportMerchantResolver.ImportRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MerchantRuleCoverageService {

    private final MerchantRuleRepository merchantRuleRepository;
    private final MerchantService merchantService;
    private final ImportMerchantResolver importMerchantResolver;

    public MerchantRuleCoverageDto coverage(Long userId, MerchantRuleCoverageRequest request) {
        Long merchantId = merchantService.requireOwnedMerchant(userId, request.merchantId()).getId();
        List<MerchantRule> rules = merchantRuleRepository.findByUserId(userId);

        List<String> covered = new ArrayList<>();
        Map<Long, MerchantRule> winners = new LinkedHashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String description : request.descriptions()) {
            if (!seen.add(description)) {
                continue;
            }
            MerchantRule winner = importMerchantResolver.firstMatchingRule(rules, new ImportRow(description, null));
            if (winner != null && merchantId.equals(winner.getMerchant().getId())) {
                covered.add(description);
                winners.putIfAbsent(winner.getId(), winner);
            }
        }

        List<MerchantRuleRefDto> refs = rules.stream()
                .filter(rule -> winners.containsKey(rule.getId()))
                .map(MerchantRuleMatchPreviewService::toRef)
                .toList();
        return new MerchantRuleCoverageDto(merchantId, covered, refs);
    }
}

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

/**
 * Tells the merchants page whether a merchant's saved rules already cover descriptions just linked
 * to it (PF-984), so it offers a new rule only when one would add something.
 *
 * <p>A description is covered when the rule import would pick for it
 * ({@link ImportMerchantResolver#firstMatchingRule}, over all the user's rules in rule order)
 * points at this merchant. A rule of another merchant that ranks first wins the description, so it
 * is not covered even if one of this merchant's rules also matches. Descriptions carry no amount,
 * so a rule with an amount range never covers one: it would only match some of its transactions.
 * The user's rules are loaded once per call.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MerchantRuleCoverageService {

    private final MerchantRuleRepository merchantRuleRepository;
    private final MerchantService merchantService;
    private final ImportMerchantResolver importMerchantResolver;

    /**
     * Finds which descriptions the merchant's rules already win.
     *
     * @param userId  the signed-in user
     * @param request the merchant and the descriptions to check
     * @return the covered descriptions and the rules that win them
     * @throws ResourceNotFoundException if the merchant is not one of the caller's own
     */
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

        // rules came in rule order, so list the winners in that order too
        List<MerchantRuleRefDto> refs = rules.stream()
                .filter(rule -> winners.containsKey(rule.getId()))
                .map(MerchantRuleMatchPreviewService::toRef)
                .toList();
        return new MerchantRuleCoverageDto(merchantId, covered, refs);
    }
}

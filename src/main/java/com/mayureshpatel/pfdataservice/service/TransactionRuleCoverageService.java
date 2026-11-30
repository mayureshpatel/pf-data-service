package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.rule.MatchableRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionRuleCoverageDto;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransactionRuleCoverageService {

    private final CategoryRuleRepository categoryRuleRepository;
    private final MerchantRuleRepository merchantRuleRepository;
    private final TransactionRepository transactionRepository;
    private final RuleMatcher ruleMatcher;

    public List<TransactionRuleCoverageDto> findCoverage(Long userId, List<Long> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return List.of();
        }
        List<CategoryRule> categoryRules = categoryRuleRepository.findByUserId(userId);
        List<MerchantRule> merchantRules = merchantRuleRepository.findByUserId(userId);

        return transactionRepository.findAllById(userId, transactionIds).stream()
                .map(transaction -> new TransactionRuleCoverageDto(
                        transaction.getId(),
                        coveredBy(transaction, categoryRules),
                        coveredBy(transaction, merchantRules)))
                .toList();
    }

    private boolean coveredBy(Transaction transaction, List<? extends MatchableRule> rules) {
        return rules.stream()
                .anyMatch(rule -> ruleMatcher.matches(transaction.getDescription(), transaction.getAmount(), rule));
    }
}

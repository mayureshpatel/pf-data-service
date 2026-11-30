package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleChangePreviewDto;
import com.mayureshpatel.pfdataservice.mapper.MerchantDtoMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MerchantRuleApplyService {

    private final MerchantRuleRepository merchantRuleRepository;
    private final TransactionRepository transactionRepository;
    private final MerchantService merchantService;
    private final ImportMerchantResolver importMerchantResolver;

    public List<MerchantRuleChangePreviewDto> preview(Long userId) {
        return computeChanges(userId);
    }

    @Transactional
    public int apply(Long userId) {
        List<MerchantRuleChangePreviewDto> changes = computeChanges(userId);
        if (changes.isEmpty()) {
            return 0;
        }
        Map<Long, Long> merchantByTransaction = new LinkedHashMap<>();
        for (MerchantRuleChangePreviewDto change : changes) {
            merchantByTransaction.put(change.transactionId(), change.merchant().id());
        }
        return transactionRepository.assignMerchantsWhereMissing(userId, merchantByTransaction);
    }

    private List<MerchantRuleChangePreviewDto> computeChanges(Long userId) {
        List<MerchantRule> rules = merchantRuleRepository.findByUserId(userId);
        if (rules.isEmpty()) {
            return List.of();
        }
        List<Transaction> candidates = transactionRepository.findMerchantlessByUserId(userId);
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<String, Long> linked = merchantService.findMatchingMerchantIds(userId,
                candidates.stream().map(Transaction::getDescription).toList());

        List<MerchantRuleChangePreviewDto> changes = new ArrayList<>();
        for (Transaction transaction : candidates) {
            if (linked.containsKey(transaction.getDescription())) {
                continue;
            }
            MerchantRule winner = importMerchantResolver.firstMatchingRule(rules,
                    new ImportMerchantResolver.ImportRow(transaction.getDescription(), transaction.getAmount()));
            if (winner != null) {
                changes.add(toChange(transaction, winner));
            }
        }
        return changes;
    }

    private static MerchantRuleChangePreviewDto toChange(Transaction transaction, MerchantRule rule) {
        return new MerchantRuleChangePreviewDto(
                transaction.getId(),
                transaction.getTransactionDate(),
                transaction.getDescription(),
                transaction.getAmount(),
                transaction.getAccount() != null ? transaction.getAccount().getName() : null,
                MerchantDtoMapper.toDto(rule.getMerchant()),
                MerchantRuleMatchPreviewService.toRef(rule));
    }
}

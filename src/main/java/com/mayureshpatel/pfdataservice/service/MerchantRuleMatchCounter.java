package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionAmountDto;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class MerchantRuleMatchCounter {

    private final RuleMatcher ruleMatcher;

    public record Counts(int descriptionCount, int transactionCount) {
    }

    public Map<Long, Counts> count(List<MerchantRule> rules, List<DescriptionAmountDto> rows) {
        Map<String, List<BigDecimal>> amountsByDescription = groupAmounts(rows);
        Map<String, String> foldedByDescription = new HashMap<>();
        for (String description : amountsByDescription.keySet()) {
            foldedByDescription.put(description, DescriptionKeys.fold(description));
        }

        Map<Long, Counts> counts = new HashMap<>();
        for (MerchantRule rule : rules) {
            counts.put(rule.getId(), countRule(rule, amountsByDescription, foldedByDescription));
        }
        return counts;
    }

    private Map<String, List<BigDecimal>> groupAmounts(List<DescriptionAmountDto> rows) {
        Map<String, List<BigDecimal>> amountsByDescription = new HashMap<>();
        for (DescriptionAmountDto row : rows) {
            if (row.description() != null) {
                amountsByDescription.computeIfAbsent(row.description(), key -> new ArrayList<>()).add(row.amount());
            }
        }
        return amountsByDescription;
    }

    private Counts countRule(MerchantRule rule, Map<String, List<BigDecimal>> amountsByDescription, Map<String, String> foldedByDescription) {
        boolean ranged = rule.getMinAmount() != null || rule.getMaxAmount() != null;
        Set<String> descriptions = new HashSet<>();
        int transactions = 0;
        for (Map.Entry<String, List<BigDecimal>> entry : amountsByDescription.entrySet()) {
            if (!ruleMatcher.matchesKeywords(entry.getKey(), rule)) {
                continue;
            }
            int matched = ranged ? countInRange(entry.getValue(), rule) : entry.getValue().size();
            if (matched > 0) {
                transactions += matched;
                descriptions.add(foldedByDescription.get(entry.getKey()));
            }
        }
        return new Counts(descriptions.size(), transactions);
    }

    private int countInRange(List<BigDecimal> amounts, MerchantRule rule) {
        int matched = 0;
        for (BigDecimal amount : amounts) {
            if (ruleMatcher.matchesAmountRange(amount, rule)) {
                matched++;
            }
        }
        return matched;
    }
}
